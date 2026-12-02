package io.arconia.observation.openinference.ai;

import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import com.arize.semconv.trace.SemanticConventions;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.AbstractMessage;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.part.MediaPart;
import org.springframework.ai.chat.messages.part.MessagePart;
import org.springframework.ai.chat.messages.part.ReasoningPart;
import org.springframework.ai.chat.messages.part.TextPart;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.chat.observation.ChatModelObservationConvention;
import org.springframework.ai.chat.observation.DefaultChatModelObservationConvention;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.content.Media;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.util.JsonHelper;
import org.springframework.util.CollectionUtils;
import org.springframework.util.MimeTypeUtils;
import org.springframework.util.StringUtils;

import tools.jackson.databind.util.RawValue;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.ai.provider.AiProviderUsage;

/**
 * {@link ChatModelObservationConvention} for OpenInference.
 */
@Incubating
public final class OpenInferenceChatModelObservationConvention extends DefaultChatModelObservationConvention {

    private final JsonHelper jsonHelper = new JsonHelper();

    private final OpenInferenceOptions openInferenceOptions;

    public OpenInferenceChatModelObservationConvention(OpenInferenceOptions openInferenceOptions) {
        this.openInferenceOptions = openInferenceOptions;
    }

    @Override
    public KeyValues getLowCardinalityKeyValues(ChatModelObservationContext context) {
        KeyValues keyValues = KeyValues.of(aiOperationType(context), aiProvider(context), llmSystem(context));
        String modelName = modelName(context);
        return modelName != null ? keyValues.and(SemanticConventions.LLM_MODEL_NAME, modelName) : keyValues;
    }

    @Override
    protected KeyValue aiOperationType(ChatModelObservationContext context) {
        return KeyValue.of(SemanticConventions.OPENINFERENCE_SPAN_KIND,
                SemanticConventions.OpenInferenceSpanKind.LLM.getValue());
    }

    @Override
    protected KeyValue aiProvider(ChatModelObservationContext context) {
        return KeyValue.of(SemanticConventions.LLM_PROVIDER,
                OpenInferenceConventionsConverters.toLlmProvider(context.getOperationMetadata().provider()));
    }

    private KeyValue llmSystem(ChatModelObservationContext context) {
        return KeyValue.of(SemanticConventions.LLM_SYSTEM,
                OpenInferenceConventionsConverters.toLlmSystem(context.getOperationMetadata().provider()));
    }

    private @Nullable String modelName(ChatModelObservationContext context) {
        if (context.getResponse() != null && StringUtils.hasText(context.getResponse().getMetadata().getModel())) {
            return context.getResponse().getMetadata().getModel();
        } else if (context.getRequest().getOptions() != null && StringUtils.hasText(context.getRequest().getOptions().getModel())) {
            return context.getRequest().getOptions().getModel();
        }
        return null;
    }

    @Override
    public KeyValues getHighCardinalityKeyValues(ChatModelObservationContext context) {
        var keyValues = KeyValues.empty();

        // Request
        keyValues = inputValue(keyValues, context);
        keyValues = llmInputMessages(keyValues, context);
        keyValues = llmInvocationParameters(keyValues, context);
        keyValues = llmRequestModelName(keyValues, context);
        keyValues = llmTools(keyValues, context);

        // Response
        keyValues = outputValue(keyValues, context);
        keyValues = llmOutputMessages(keyValues, context);
        keyValues = llmResponseModelName(keyValues, context);
        keyValues = responseFinishReasons(keyValues, context);
        keyValues = responseId(keyValues, context);
        keyValues = usageInputTokens(keyValues, context);
        keyValues = usageOutputTokens(keyValues, context);
        keyValues = usageTotalTokens(keyValues, context);

        return keyValues;
    }

    // Request

    private KeyValues inputValue(KeyValues keyValues, ChatModelObservationContext context) {
        if (openInferenceOptions.isHideInputs() || openInferenceOptions.isHideInputMessages()
                || openInferenceOptions.isHideInputText()) {
            return keyValues.and(SemanticConventions.INPUT_VALUE, OpenInferenceOptions.REDACTED_PLACEHOLDER,
                    SemanticConventions.INPUT_MIME_TYPE, MimeTypeUtils.TEXT_PLAIN_VALUE);
        }
        if (CollectionUtils.isEmpty(context.getRequest().getInstructions())) {
            return keyValues;
        }
        List<Map<String, Object>> messages = new ArrayList<>();
        for (Message message : context.getRequest().getInstructions()) {
            if (message instanceof ToolResponseMessage toolResponseMessage) {
                toolResponseMessage.getResponses().forEach(response -> messages.add(toolResponseValue(response)));
            } else {
                messages.add(messageValue(message));
            }
        }
        return keyValues.and(SemanticConventions.INPUT_VALUE, jsonHelper.toJson(Map.of("messages", messages)),
                SemanticConventions.INPUT_MIME_TYPE, MimeTypeUtils.APPLICATION_JSON_VALUE);
    }

    private KeyValues llmRequestModelName(KeyValues keyValues, ChatModelObservationContext context) {
        if (context.getRequest().getOptions() != null && StringUtils.hasText(context.getRequest().getOptions().getModel())) {
            return keyValues.and(SemanticConventions.LLM_REQUEST_MODEL_NAME, context.getRequest().getOptions().getModel());
        }
        return keyValues;
    }

    private KeyValues llmInputMessages(KeyValues keyValues, ChatModelObservationContext context) {
        if (openInferenceOptions.isHideInputs() || openInferenceOptions.isHideInputMessages()) {
            // Left out rather than redacted, as the OpenInference instrumentations do: the attribute holds a list or
            // JSON, which a placeholder string would break for the consumers.
            return keyValues;
        }

        if (CollectionUtils.isEmpty(context.getRequest().getInstructions())) {
            return keyValues;
        }

        List<KeyValue> messageKeyValues = new ArrayList<>();
        int i = 0;
        for (Message message : context.getRequest().getInstructions()) {
            if (message instanceof ToolResponseMessage toolResponseMessage) {
                for (ToolResponseMessage.ToolResponse toolResponse : toolResponseMessage.getResponses()) {
                    String messagePrefix = SemanticConventions.LLM_INPUT_MESSAGES + "." + i;
                    messageKeyValues.add(KeyValue.of(messagePrefix + "." + SemanticConventions.MESSAGE_ROLE,
                            message.getMessageType().getValue()));
                    if (StringUtils.hasText(toolResponse.id())) {
                        messageKeyValues.add(KeyValue.of(messagePrefix + "." + SemanticConventions.MESSAGE_TOOL_CALL_ID,
                                toolResponse.id()));
                    }
                    // The name and the response data are null for results built from parts without them,
                    // such as a result with media only.
                    if (StringUtils.hasText(toolResponse.name())) {
                        messageKeyValues.add(KeyValue.of(messagePrefix + "." + SemanticConventions.MESSAGE_NAME,
                                toolResponse.name()));
                    }
                    messageKeyValues.add(KeyValue.of(messagePrefix + "." + SemanticConventions.MESSAGE_CONTENT,
                            openInferenceOptions.isHideInputText() ? OpenInferenceOptions.REDACTED_PLACEHOLDER
                                    : Objects.requireNonNullElse(toolResponse.responseData(), "")));
                    i++;
                }
                continue;
            }

            String messagePrefix = SemanticConventions.LLM_INPUT_MESSAGES + "." + i;
            messageKeyValues.add(KeyValue.of(messagePrefix + "." + SemanticConventions.MESSAGE_ROLE,
                    message.getMessageType().getValue()));
            addMessageContent(messageKeyValues, messagePrefix, message,
                    openInferenceOptions.isHideInputText(), openInferenceOptions.isHideInputImages());

            if (message instanceof AssistantMessage assistantMessage) {
                String toolCallObservationPrefix = messagePrefix + "." + SemanticConventions.MESSAGE_TOOL_CALLS;
                addToolCalls(messageKeyValues, assistantMessage.getToolCalls(), toolCallObservationPrefix, openInferenceOptions.isHideInputText());
            }
            i++;
        }
        return keyValues.and(messageKeyValues);
    }

    private KeyValues llmInvocationParameters(KeyValues keyValues, ChatModelObservationContext context) {
        if (openInferenceOptions.isHideLlmInvocationParameters()) {
            // Left out rather than redacted, as the OpenInference instrumentations do: the attribute holds a list or
            // JSON, which a placeholder string would break for the consumers.
            return keyValues;
        }

        ChatOptions options = context.getRequest().getOptions();
        if (options == null) {
            return keyValues;
        }

        Map<String, Object> invocationParameters = new HashMap<>();

        if (options.getFrequencyPenalty() != null) {
            invocationParameters.put("frequency_penalty", options.getFrequencyPenalty());
        }
        if (options.getMaxTokens() != null) {
            invocationParameters.put("max_tokens", options.getMaxTokens());
        }
        if (options.getPresencePenalty() != null) {
            invocationParameters.put("presence_penalty", options.getPresencePenalty());
        }
        if (!CollectionUtils.isEmpty(options.getStopSequences())) {
            invocationParameters.put("stop_sequences", options.getStopSequences());
        }
        if (options.getTemperature() != null) {
            invocationParameters.put("temperature", options.getTemperature());
        }
        if (options.getTopK() != null) {
            invocationParameters.put("top_k", options.getTopK());
        }
        if (options.getTopP() != null) {
            invocationParameters.put("top_p", options.getTopP());
        }

        return keyValues.and(SemanticConventions.LLM_INVOCATION_PARAMETERS, jsonHelper.toJson(invocationParameters));
    }

    private KeyValues llmTools(KeyValues keyValues, ChatModelObservationContext context) {
        if (openInferenceOptions.isHideInputs() || openInferenceOptions.isHideLlmTools()) {
            // Left out rather than redacted, as the OpenInference instrumentations do: the attribute holds a list or
            // JSON, which a placeholder string would break for the consumers.
            return keyValues;
        }

        if (!(context.getRequest().getOptions() instanceof ToolCallingChatOptions options)) {
            return keyValues;
        }

        List<ToolCallback> toolCallbacks = Objects.requireNonNullElse(options.getToolCallbacks(), List.of());
        List<KeyValue> toolKeyValues = new ArrayList<>();
        for (int i = 0; i < toolCallbacks.size(); i++) {
            Map<String,Object> toolDefinition = new HashMap<>();
            toolDefinition.put("type", "function");
            toolDefinition.put("function", Map.of(
                    "name", toolCallbacks.get(i).getToolDefinition().name(),
                    "description", toolCallbacks.get(i).getToolDefinition().description(),
                    "parameters", toolParameters(toolCallbacks.get(i).getToolDefinition().inputSchema())
            ));
            String toolPrefix = SemanticConventions.LLM_TOOLS + "." + i + ".";
            toolKeyValues.add(KeyValue.of(toolPrefix + SemanticConventions.TOOL_NAME,
                    toolCallbacks.get(i).getToolDefinition().name()));
            if (StringUtils.hasText(toolCallbacks.get(i).getToolDefinition().description())) {
                toolKeyValues.add(KeyValue.of(toolPrefix + SemanticConventions.TOOL_DESCRIPTION,
                        toolCallbacks.get(i).getToolDefinition().description()));
            }
            toolKeyValues.add(KeyValue.of(toolPrefix + SemanticConventions.TOOL_JSON_SCHEMA, jsonHelper.toJson(toolDefinition)));
        }
        return keyValues.and(toolKeyValues);
    }

    /**
     * Embeds the input schema of a tool in the tool definition as it is, since it's already JSON.
     * A schema that isn't valid JSON is recorded as a string rather than failing the observation.
     */
    private static Object toolParameters(String inputSchema) {
        return OpenInferenceJson.isValid(inputSchema) ? new RawValue(inputSchema) : inputSchema;
    }

    // Response

    private KeyValues outputValue(KeyValues keyValues, ChatModelObservationContext context) {
        if (openInferenceOptions.isHideOutputs() || openInferenceOptions.isHideOutputMessages()
                || openInferenceOptions.isHideOutputText()) {
            return keyValues.and(SemanticConventions.OUTPUT_VALUE, OpenInferenceOptions.REDACTED_PLACEHOLDER,
                    SemanticConventions.OUTPUT_MIME_TYPE, MimeTypeUtils.TEXT_PLAIN_VALUE);
        }
        if (context.getResponse() == null || CollectionUtils.isEmpty(context.getResponse().getResults())) {
            return keyValues;
        }
        List<Map<String, Object>> messages = new ArrayList<>();
        for (Generation generation : context.getResponse().getResults()) {
            messages.add(messageValue(generation.getOutput()));
        }
        return keyValues.and(SemanticConventions.OUTPUT_VALUE, jsonHelper.toJson(Map.of("messages", messages)),
                SemanticConventions.OUTPUT_MIME_TYPE, MimeTypeUtils.APPLICATION_JSON_VALUE);
    }

    private KeyValues llmResponseModelName(KeyValues keyValues, ChatModelObservationContext context) {
        if (context.getResponse() != null && StringUtils.hasText(context.getResponse().getMetadata().getModel())) {
            return keyValues.and(SemanticConventions.LLM_RESPONSE_MODEL_NAME, context.getResponse().getMetadata().getModel());
        }
        return keyValues;
    }

    private KeyValues llmOutputMessages(KeyValues keyValues, ChatModelObservationContext context) {
        if (openInferenceOptions.isHideOutputs() || openInferenceOptions.isHideOutputMessages()) {
            // Left out rather than redacted, as the OpenInference instrumentations do: the attribute holds a list or
            // JSON, which a placeholder string would break for the consumers.
            return keyValues;
        }

        if (context.getResponse() == null || CollectionUtils.isEmpty(context.getResponse().getResults())) {
            return keyValues;
        }

        List<Generation> generations = context.getResponse().getResults();
        List<KeyValue> messageKeyValues = new ArrayList<>();
        for (int i = 0; i < generations.size(); i++) {
            AssistantMessage message = generations.get(i).getOutput();
            messageKeyValues.add(KeyValue.of(
                    SemanticConventions.LLM_OUTPUT_MESSAGES + "." + i + "." + SemanticConventions.MESSAGE_ROLE,
                    message.getMessageType().getValue()
            ));
            addMessageContent(messageKeyValues,
                    SemanticConventions.LLM_OUTPUT_MESSAGES + "." + i,
                    message,
                    openInferenceOptions.isHideOutputText(),
                    false);

            String toolCallObservationPrefix = SemanticConventions.LLM_OUTPUT_MESSAGES + "." + i + "." + SemanticConventions.MESSAGE_TOOL_CALLS;
            addToolCalls(messageKeyValues, message.getToolCalls(), toolCallObservationPrefix, openInferenceOptions.isHideOutputText());
        }
        return keyValues.and(messageKeyValues);
    }

    @Override
    protected KeyValues responseFinishReasons(KeyValues keyValues, ChatModelObservationContext context) {
        if (context.getResponse() != null && context.getResponse().getResult() != null) {
            var finishReason = context.getResponse().getResult().getMetadata().getFinishReason();
            if (StringUtils.hasText(finishReason)) {
                return keyValues.and(
                        SemanticConventions.LLM_FINISH_REASON,
                        finishReason);
            }
        }
        return keyValues;
    }

    @Override
    protected KeyValues usageInputTokens(KeyValues keyValues, ChatModelObservationContext context) {
        Usage usage = reportedUsage(context);
        if (usage != null) {
            return keyValues.and(SemanticConventions.LLM_TOKEN_COUNT_PROMPT, String.valueOf(usage.getPromptTokens()));
        }
        return keyValues;
    }

    /**
     * Records the completion tokens including the reasoning tokens, which the specification counts as part of them,
     * also for the providers whose usage leaves them out.
     */
    @Override
    protected KeyValues usageOutputTokens(KeyValues keyValues, ChatModelObservationContext context) {
        Usage usage = reportedUsage(context);
        if (usage != null) {
            return keyValues.and(SemanticConventions.LLM_TOKEN_COUNT_COMPLETION, String.valueOf(AiProviderUsage.outputTokens(usage)));
        }
        return keyValues;
    }

    @Override
    protected KeyValues usageTotalTokens(KeyValues keyValues, ChatModelObservationContext context) {
        Usage usage = reportedUsage(context);
        if (usage != null) {
            return keyValues.and(SemanticConventions.LLM_TOKEN_COUNT_TOTAL, String.valueOf(usage.getTotalTokens()));
        }
        return keyValues;
    }

    /**
     * Returns the token usage of the response when the provider reported it. Spring AI falls back to
     * {@link EmptyUsage} when it didn't, such as for streaming responses without usage, and its zeros
     * would show up as free calls in the token counts.
     */
    private static @Nullable Usage reportedUsage(ChatModelObservationContext context) {
        if (context.getResponse() == null) {
            return null;
        }
        Usage usage = context.getResponse().getMetadata().getUsage();
        return usage instanceof EmptyUsage ? null : usage;
    }

    // Utils

    /**
     * Builds the JSON representation of a message for {@code input.value} and {@code output.value}.
     * Media content is left out, since the messages attributes already carry it within the configured limits.
     */
    private Map<String, Object> messageValue(Message message) {
        Map<String, Object> messageMap = new LinkedHashMap<>();
        messageMap.put("role", message.getMessageType().getValue());
        messageMap.put("content", Objects.requireNonNullElse(message.getText(), ""));
        if (message instanceof AssistantMessage assistantMessage && !CollectionUtils.isEmpty(assistantMessage.getToolCalls())) {
            List<Map<String, Object>> toolCalls = new ArrayList<>();
            for (AssistantMessage.ToolCall toolCall : assistantMessage.getToolCalls()) {
                Map<String, Object> toolCallMap = new LinkedHashMap<>();
                if (StringUtils.hasText(toolCall.id())) {
                    toolCallMap.put("id", toolCall.id());
                }
                toolCallMap.put("type", "function");
                toolCallMap.put("function", Map.of("name", toolCall.name(), "arguments", toolCall.arguments()));
                toolCalls.add(toolCallMap);
            }
            messageMap.put("tool_calls", toolCalls);
        }
        return messageMap;
    }

    private Map<String, Object> toolResponseValue(ToolResponseMessage.ToolResponse response) {
        Map<String, Object> messageMap = new LinkedHashMap<>();
        messageMap.put("role", "tool");
        if (StringUtils.hasText(response.id())) {
            messageMap.put("tool_call_id", response.id());
        }
        if (StringUtils.hasText(response.name())) {
            messageMap.put("name", response.name());
        }
        messageMap.put("content", Objects.requireNonNullElse(response.responseData(), ""));
        return messageMap;
    }

    /**
     * Records the content of a message. A message with only text gets a single {@code message.content}, while a
     * message holding reasoning or media gets {@code message.contents} items, in the order the model produced them:
     * text, reasoning, and media. Reasoning counts as text, so the options hiding text hide it too. Reasoning that
     * the provider returned only in encrypted form can't be read and is left out, like the provider tokens needed to
     * replay it.
     */
    private void addMessageContent(List<KeyValue> messageKeyValues, String messagePrefix, Message message,
                                   boolean hideText, boolean hideImages) {
        if (!hasContentItems(message)) {
            if (hideText) {
                messageKeyValues.add(KeyValue.of(messagePrefix + "." + SemanticConventions.MESSAGE_CONTENT,
                        OpenInferenceOptions.REDACTED_PLACEHOLDER));
                return;
            }
            messageKeyValues.add(KeyValue.of(messagePrefix + "." + SemanticConventions.MESSAGE_CONTENT,
                    message.getText() != null ? message.getText() : ""));
            return;
        }

        String contentsPrefix = messagePrefix + "." + SemanticConventions.MESSAGE_CONTENTS;
        int contentIndex = 0;
        for (MessagePart part : ((AbstractMessage) message).getParts()) {
            String entryPrefix = contentsPrefix + "." + contentIndex;
            if (part instanceof TextPart textPart && StringUtils.hasText(textPart.text())) {
                addTextContent(messageKeyValues, entryPrefix, "text", textPart.text(), hideText);
                contentIndex++;
            } else if (part instanceof ReasoningPart reasoningPart) {
                String reasoning = reasoningText(reasoningPart);
                if (reasoning != null) {
                    addTextContent(messageKeyValues, entryPrefix, "reasoning", reasoning, hideText);
                    contentIndex++;
                }
            } else if (part instanceof MediaPart mediaPart) {
                addMediaContent(messageKeyValues, entryPrefix, mediaPart.media(), hideImages);
                contentIndex++;
            }
        }
    }

    /**
     * Whether the message holds content that only {@code message.contents} can carry: media or readable reasoning.
     */
    private static boolean hasContentItems(Message message) {
        if (!(message instanceof AbstractMessage abstractMessage)) {
            return false;
        }
        return abstractMessage.getParts().stream().anyMatch(part -> part instanceof MediaPart
                || (part instanceof ReasoningPart reasoningPart && reasoningText(reasoningPart) != null));
    }

    private static void addTextContent(List<KeyValue> messageKeyValues, String entryPrefix, String type, String text,
                                       boolean hideText) {
        messageKeyValues.add(KeyValue.of(entryPrefix + "." + SemanticConventions.MESSAGE_CONTENT_TYPE, type));
        messageKeyValues.add(KeyValue.of(entryPrefix + "." + SemanticConventions.MESSAGE_CONTENT_TEXT,
                hideText ? OpenInferenceOptions.REDACTED_PLACEHOLDER : text));
    }

    /**
     * Returns the readable reasoning of a reasoning part: its full text, or else its summary. Returns {@code null}
     * when the provider returned the reasoning only in encrypted form.
     */
    private static @Nullable String reasoningText(ReasoningPart reasoningPart) {
        if (StringUtils.hasText(reasoningPart.text())) {
            return reasoningPart.text();
        }
        return StringUtils.hasText(reasoningPart.summary()) ? reasoningPart.summary() : null;
    }

    /**
     * Records a media content item with the content type matching its MIME type, and as a document when it's
     * neither an image, an audio, nor a video, such as a PDF. As the OpenInference specification requires, audio
     * and video have no MIME type attribute, since consumers infer it from the URL, and the document name isn't
     * recorded, since Spring AI generates one when the request doesn't state it.
     */
    private void addMediaContent(List<KeyValue> messageKeyValues, String entryPrefix, Media media, boolean hideImages) {
        String typeKey = entryPrefix + "." + SemanticConventions.MESSAGE_CONTENT_TYPE;
        switch (media.getMimeType().getType()) {
            case "image" -> {
                messageKeyValues.add(KeyValue.of(typeKey, "image"));
                messageKeyValues.add(KeyValue.of(
                        entryPrefix + "." + SemanticConventions.MESSAGE_CONTENT_IMAGE + "." + SemanticConventions.IMAGE_URL,
                        hideImages ? OpenInferenceOptions.REDACTED_PLACEHOLDER : resolveMediaUrl(media)));
            }
            case "audio" -> {
                messageKeyValues.add(KeyValue.of(typeKey, "audio"));
                messageKeyValues.add(KeyValue.of(
                        entryPrefix + "." + SemanticConventions.MESSAGE_CONTENT_AUDIO + "." + SemanticConventions.AUDIO_URL,
                        resolveMediaUrl(media)));
            }
            case "video" -> {
                messageKeyValues.add(KeyValue.of(typeKey, "video"));
                messageKeyValues.add(KeyValue.of(
                        entryPrefix + "." + SemanticConventions.MESSAGE_CONTENT_VIDEO + "." + SemanticConventions.VIDEO_URL,
                        resolveMediaUrl(media)));
            }
            default -> {
                String documentPrefix = entryPrefix + "." + SemanticConventions.MESSAGE_CONTENT_DOCUMENT + ".";
                messageKeyValues.add(KeyValue.of(typeKey, "document"));
                messageKeyValues.add(KeyValue.of(documentPrefix + SemanticConventions.DOCUMENT_URL, resolveMediaUrl(media)));
                messageKeyValues.add(KeyValue.of(documentPrefix + SemanticConventions.DOCUMENT_MIME_TYPE,
                        media.getMimeType().toString()));
            }
        }
    }

    private String resolveMediaUrl(Media media) {
        Object data = media.getData();
        if (data instanceof byte[] bytes) {
            return base64DataUri(media, 4 * ((bytes.length + 2) / 3), () -> Base64.getEncoder().encodeToString(bytes));
        }
        if (data instanceof String url) {
            if (url.startsWith("data:") && url.contains(";base64,")) {
                return limitBase64DataUri(url);
            }
            // Plain base64, which Spring AI accepts too: a URI always has a colon after its scheme.
            if (url.indexOf(':') < 0) {
                return base64DataUri(media, url.length(), () -> url);
            }
            return url;
        }
        return "";
    }

    /**
     * Builds a base64 data URI for media carried inline, unless it would be longer than the configured maximum
     * length, so that media too large to record is never encoded.
     */
    private String base64DataUri(Media media, int encodedLength, Supplier<String> encodedContent) {
        String prefix = "data:" + media.getMimeType() + ";base64,";
        if (prefix.length() + encodedLength > openInferenceOptions.getBase64ImageMaxLength()) {
            return OpenInferenceOptions.REDACTED_PLACEHOLDER;
        }
        return prefix + encodedContent.get();
    }

    /**
     * Redacts a base64 data URI longer than the configured maximum length, as the OpenInference
     * specification requires. A truncated data URI would be invalid.
     */
    private String limitBase64DataUri(String dataUri) {
        if (dataUri.length() > openInferenceOptions.getBase64ImageMaxLength()) {
            return OpenInferenceOptions.REDACTED_PLACEHOLDER;
        }
        return dataUri;
    }

    private void addToolCalls(List<KeyValue> messageKeyValues, List<AssistantMessage.ToolCall> toolCalls, String observationPrefix, boolean hideText) {
        if (CollectionUtils.isEmpty(toolCalls)) {
            return;
        }
        for (int t = 0; t < toolCalls.size(); t++) {
            AssistantMessage.ToolCall toolCall = toolCalls.get(t);
            // Spring AI reports an empty id when the provider doesn't return one, such as Google GenAI.
            if (StringUtils.hasText(toolCall.id())) {
                messageKeyValues.add(KeyValue.of(
                        observationPrefix + "." + t + "." + SemanticConventions.TOOL_CALL_ID,
                        toolCall.id()
                ));
            }
            messageKeyValues.add(KeyValue.of(
                    observationPrefix + "." + t + "." + SemanticConventions.TOOL_CALL_FUNCTION_NAME,
                    toolCall.name()
            ));
            if (hideText) {
                messageKeyValues.add(KeyValue.of(
                        observationPrefix + "." + t + "." + SemanticConventions.TOOL_CALL_FUNCTION_ARGUMENTS_JSON,
                        OpenInferenceOptions.REDACTED_PLACEHOLDER
                ));
            } else {
                messageKeyValues.add(KeyValue.of(
                        observationPrefix + "." + t + "." + SemanticConventions.TOOL_CALL_FUNCTION_ARGUMENTS_JSON,
                        toolCall.arguments()
                ));
            }
        }
    }

}
