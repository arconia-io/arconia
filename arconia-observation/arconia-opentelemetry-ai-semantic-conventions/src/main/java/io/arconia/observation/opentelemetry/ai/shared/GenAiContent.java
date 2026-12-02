package io.arconia.observation.opentelemetry.ai.shared;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import tools.jackson.databind.util.RawValue;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.AbstractMessage;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.part.MediaPart;
import org.springframework.ai.chat.messages.part.StreamingParts;
import org.springframework.ai.chat.messages.part.ToolCallPart;
import org.springframework.ai.chat.messages.part.ToolResultPart;
import org.springframework.ai.chat.messages.part.UnknownPart;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.content.Media;
import org.springframework.ai.image.ImageMessage;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.util.JsonHelper;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Internal;

/**
 * Record types representing the OpenTelemetry GenAI semantic convention schemas for input
 * and output messages, with factory methods to convert from Spring AI types.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/gen-ai/gen-ai-input-messages.json">Input Messages Schema</a>
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/gen-ai/gen-ai-output-messages.json">Output Messages Schema</a>
 */
@Internal
public final class GenAiContent {

    /**
     * Maximum length of the base64 content of a blob part. Larger media is left out, to bound the size of the spans
     * and events that carry the messages: the conventions require a blob part to carry its content.
     */
    public static final int BLOB_CONTENT_MAX_LENGTH = 32_000;

    private static final JsonHelper jsonHelper = new JsonHelper();

    private GenAiContent() {}

    // Types

    public sealed interface MessagePart
            permits TextPart, ReasoningPart, ToolCallRequestPart, ToolCallResponsePart, BlobPart, UriPart {
    }

    public record TextPart(String type, String content) implements MessagePart {
        public TextPart(String content) {
            this("text", content);
        }
    }

    public record ReasoningPart(String type, String content) implements MessagePart {
        public ReasoningPart(String content) {
            this("reasoning", content);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ToolCallRequestPart(String type, String id, String name, Object arguments) implements MessagePart {
        public ToolCallRequestPart(String id, String name, Object arguments) {
            this("tool_call", id, name, arguments);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ToolCallResponsePart(String type, @Nullable String id, Object response) implements MessagePart {
        public ToolCallResponsePart(@Nullable String id, Object response) {
            this("tool_call_response", id, response);
        }
    }

    public record BlobPart(String type, String modality,
            @JsonProperty("mime_type") String mimeType, String content) implements MessagePart {
        public BlobPart(String modality, String mimeType, String content) {
            this("blob", modality, mimeType, content);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record UriPart(String type, String modality,
            @JsonProperty("mime_type") String mimeType, String uri) implements MessagePart {
        public UriPart(String modality, String mimeType, String uri) {
            this("uri", modality, mimeType, uri);
        }
    }

    public record InputMessage(String role, List<MessagePart> parts) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record OutputMessage(String role, List<MessagePart> parts,
            @JsonProperty("finish_reason") @Nullable String finishReason) {
    }

    // Converters

    public static List<InputMessage> fromMessages(List<Message> messages) {
        List<InputMessage> inputMessages = new ArrayList<>();
        for (Message message : messages) {
            List<MessagePart> parts = fromParts(message);
            if (!parts.isEmpty()) {
                inputMessages.add(new InputMessage(message.getMessageType().getValue(), parts));
            }
        }
        return inputMessages;
    }

    /**
     * Converts the messages of an image prompt into user messages, with their text and any media sent along,
     * such as an image to edit.
     */
    public static List<InputMessage> fromImageMessages(List<ImageMessage> messages) {
        List<InputMessage> inputMessages = new ArrayList<>();
        for (ImageMessage message : messages) {
            List<MessagePart> parts = new ArrayList<>();
            if (StringUtils.hasText(message.getText())) {
                parts.add(new TextPart(message.getText()));
            }
            for (Media media : message.getMedia()) {
                addMediaPart(parts, media);
            }
            if (!parts.isEmpty()) {
                inputMessages.add(new InputMessage(MessageType.USER.getValue(), parts));
            }
        }
        return inputMessages;
    }

    /**
     * Returns a single user message carrying the given text, such as the text a speech model reads out.
     */
    public static List<InputMessage> fromUserText(String text) {
        return List.of(new InputMessage(MessageType.USER.getValue(), List.of(new TextPart(text))));
    }

    /**
     * Returns a single assistant message carrying the given text, such as the transcript of a transcription model.
     */
    public static List<OutputMessage> fromAssistantText(String text) {
        return List.of(new OutputMessage(MessageType.ASSISTANT.getValue(), List.of(new TextPart(text)), "stop"));
    }

    public static List<OutputMessage> fromGenerations(List<Generation> generations) {
        List<OutputMessage> outputMessages = new ArrayList<>();
        for (Generation generation : generations) {
            AssistantMessage message = generation.getOutput();
            List<MessagePart> parts = fromParts(message);
            String reportedFinishReason = generation.getMetadata().getFinishReason();
            if (!parts.isEmpty() || StringUtils.hasText(reportedFinishReason)) {
                outputMessages.add(new OutputMessage(message.getMessageType().getValue(), parts,
                        toFinishReason(reportedFinishReason, message)));
            }
        }
        return outputMessages;
    }

    /**
     * Converts the parts of a message in their order, so that text, reasoning, and tool calls appear as the model
     * produced them. Streamed tool-call argument deltas aren't tool calls and are skipped, like the parts Spring AI
     * keeps as raw provider payloads, which have no counterpart in the conventions. A message that doesn't hold
     * parts, from a custom {@link Message} implementation, is converted from its text.
     */
    private static List<MessagePart> fromParts(Message message) {
        List<MessagePart> parts = new ArrayList<>();
        if (!(message instanceof AbstractMessage abstractMessage)) {
            if (StringUtils.hasText(message.getText())) {
                parts.add(new TextPart(message.getText()));
            }
            return parts;
        }
        for (org.springframework.ai.chat.messages.part.MessagePart part : abstractMessage.getParts()) {
            switch (part) {
                case org.springframework.ai.chat.messages.part.TextPart textPart -> {
                    if (StringUtils.hasText(textPart.text())) {
                        parts.add(new TextPart(textPart.text()));
                    }
                }
                case org.springframework.ai.chat.messages.part.ReasoningPart reasoningPart -> {
                    String reasoning = reasoningText(reasoningPart);
                    if (reasoning != null) {
                        parts.add(new ReasoningPart(reasoning));
                    }
                }
                case ToolCallPart toolCallPart -> {
                    if (!StreamingParts.isPartial(toolCallPart)) {
                        AssistantMessage.ToolCall toolCall = toolCallPart.toolCall();
                        parts.add(new ToolCallRequestPart(
                                toolCall.id(), toolCall.name(), toolCallArguments(toolCall.arguments())));
                    }
                }
                case ToolResultPart toolResultPart ->
                        // A result with no text, such as one with media only, has no response data, but the
                        // conventions require the response.
                        parts.add(new ToolCallResponsePart(toolResultPart.id(),
                                Objects.requireNonNullElse(toolResultPart.toToolResponse().responseData(), "")));
                case MediaPart mediaPart -> addMediaPart(parts, mediaPart.media());
                case UnknownPart unknownPart -> {
                    // Raw provider payloads, such as server-side tool calls, have no counterpart in the conventions.
                }
            }
        }
        return parts;
    }

    /**
     * Returns the readable reasoning of a reasoning part: its full text, or else its summary. Returns {@code null}
     * when the provider returned the reasoning only in encrypted form, which can't be recorded.
     */
    public static @Nullable String reasoningText(org.springframework.ai.chat.messages.part.ReasoningPart reasoningPart) {
        if (StringUtils.hasText(reasoningPart.text())) {
            return reasoningPart.text();
        }
        return StringUtils.hasText(reasoningPart.summary()) ? reasoningPart.summary() : null;
    }

    /**
     * Returns the finish reason required by the output messages schema, using the well-known values of the
     * conventions. When the provider doesn't report one, it's inferred from the message: a tool call or a stop.
     */
    private static String toFinishReason(@Nullable String reportedFinishReason, AssistantMessage message) {
        if (StringUtils.hasText(reportedFinishReason)) {
            return GenAiConventionsConverter.toFinishReason(reportedFinishReason);
        }
        return message.hasToolCalls() ? "tool_call" : "stop";
    }

    /**
     * Converts the tools available to the model in a request into tool definitions,
     * returning an empty list when the request has no tools. The {@code parameters} of each definition
     * hold the input schema of the tool as raw JSON, to be serialised as it is.
     *
     * @see <a href="https://opentelemetry.io/docs/specs/semconv/gen-ai/gen-ai-tool-definitions.json">Tool Definitions Schema</a>
     */
    public static List<Map<String, Object>> toolDefinitions(@Nullable ChatOptions options) {
        if (!(options instanceof ToolCallingChatOptions toolCallingOptions)
                || CollectionUtils.isEmpty(toolCallingOptions.getToolCallbacks())) {
            return List.of();
        }
        List<Map<String, Object>> toolDefinitions = new ArrayList<>();
        for (ToolCallback toolCallback : toolCallingOptions.getToolCallbacks()) {
            Map<String, Object> toolDefinition = new HashMap<>();
            toolDefinition.put("type", "function");
            toolDefinition.put("name", toolCallback.getToolDefinition().name());
            toolDefinition.put("description", toolCallback.getToolDefinition().description());
            toolDefinition.put("parameters", rawInputSchema(toolCallback.getToolDefinition().inputSchema()));
            toolDefinitions.add(toolDefinition);
        }
        return toolDefinitions;
    }

    private static void addMediaPart(List<MessagePart> parts, Media media) {
        String modality = media.getMimeType().getType();
        String mimeType = media.getMimeType().toString();
        if (media.getData() instanceof byte[] bytes) {
            // The encoded length is computed upfront, so that media too large to record is never encoded.
            if (4 * ((bytes.length + 2) / 3) <= BLOB_CONTENT_MAX_LENGTH) {
                parts.add(new BlobPart(modality, mimeType, Base64.getEncoder().encodeToString(bytes)));
            }
            return;
        }
        String data = media.getData().toString();
        int contentStart = base64ContentStart(data);
        if (contentStart < 0) {
            parts.add(new UriPart(modality, mimeType, data));
        } else if (data.length() - contentStart <= BLOB_CONTENT_MAX_LENGTH) {
            parts.add(new BlobPart(modality, mimeType, data.substring(contentStart)));
        }
    }

    /**
     * Returns where the base64 content starts when the data carries the media inline, like bytes do, either as a
     * base64 data URI or as plain base64, which Spring AI accepts too. Returns -1 when the data is a URI pointing to
     * the media: a URI always has a colon after its scheme, which plain base64 never contains.
     */
    private static int base64ContentStart(String data) {
        if (data.startsWith("data:")) {
            int separator = data.indexOf(";base64,");
            return separator >= 0 ? separator + ";base64,".length() : -1;
        }
        return data.indexOf(':') < 0 ? 0 : -1;
    }

    /**
     * Converts the arguments of a tool call into the JSON value they represent, an empty object when there are none.
     * Arguments that aren't valid JSON, such as a tool call truncated by the model, are returned as the original
     * string: the observation describes the model call, it must never fail it.
     */
    public static Object toolCallArguments(String arguments) {
        if (!StringUtils.hasText(arguments)) {
            return Map.of();
        }
        try {
            return Objects.requireNonNullElse(jsonHelper.fromJson(arguments, Object.class), Map.of());
        } catch (RuntimeException ex) {
            return arguments;
        }
    }

    /**
     * Embeds the input schema of a tool in the tool definition as it is, since it's already JSON.
     * A schema that isn't valid JSON is recorded as a string rather than failing the observation.
     */
    private static Object rawInputSchema(String inputSchema) {
        return GenAiJson.isValid(inputSchema) ? new RawValue(inputSchema) : inputSchema;
    }

}
