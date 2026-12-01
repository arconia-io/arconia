package io.arconia.observation.opentelemetry.ai.openlit;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.json.JSONException;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.messages.part.OpaquePayload;
import org.springframework.ai.chat.messages.part.ReasoningPart;
import org.springframework.ai.chat.messages.part.TextPart;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.StructuredOutputChatOptions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.observation.conventions.AiProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.GenAiConventionFlavor;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenLitChatModelObservationConvention}.
 */
class OpenLitChatModelObservationConventionTests {

    private final OpenTelemetryAiConventionsProperties properties = new OpenTelemetryAiConventionsProperties();
    private final OpenLitChatModelObservationConvention convention =
            new OpenLitChatModelObservationConvention(properties);

    @Test
    void shouldHaveName() {
        assertThat(convention.getName())
                .isEqualTo("gen_ai.client.operation.duration");
    }

    @Test
    void shouldRecordReasoningAsContentReasoningWhenContentIsCaptured() {
        properties.setFlavor(GenAiConventionFlavor.OPENLIT);
        ChatModelObservationContext context = createContext("qwen3");
        context.setResponse(ChatResponse.builder().generations(List.of(new Generation(AssistantMessage.builder()
                .parts(List.of(
                        ReasoningPart.of("The user asks about France."),
                        new ReasoningPart(null, null, new OpaquePayload("openai", "encrypted_content", "gAAAA"), Map.of()),
                        ReasoningPart.of("The capital is Paris."),
                        TextPart.of("Paris.")))
                .build()))).build());

        assertThat(convention.getHighCardinalityKeyValues(context)).contains(KeyValue.of("gen_ai.content.reasoning",
                "The user asks about France.\n\nThe capital is Paris."));
    }

    @Test
    void shouldNotRecordReasoningWhenContentIsNotCaptured() {
        properties.setCaptureMessageContent(false);
        ChatModelObservationContext context = createContext("qwen3");
        context.setResponse(ChatResponse.builder().generations(List.of(new Generation(AssistantMessage.builder()
                .parts(List.of(ReasoningPart.of("The user asks about France."), TextPart.of("Paris.")))
                .build()))).build());

        assertThat(convention.getHighCardinalityKeyValues(context)).extracting(KeyValue::getKey)
                .doesNotContain("gen_ai.content.reasoning");
    }

    @Test
    void contextualNameWhenModelIsDefined() {
        ChatModelObservationContext context = createContext("mistral");
        assertThat(convention.getContextualName(context)).isEqualTo("chat mistral");
    }

    @Test
    void shouldHaveLowCardinalityKeyValues() {
        ChatModelObservationContext context = createContext("mistral");

        assertThat(convention.getLowCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "chat"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "spring_ai"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey(), "mistral")
        );
    }

    @Test
    void shouldUseOpenLitProviderNameForGoogleGenAi() {
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(Prompt.builder().content("Hey").chatOptions(ChatOptions.builder().model("gemini").build()).build())
                .provider(AiProvider.GOOGLE_GENAI_AI.value())
                .build();

        assertThat(convention.getLowCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "gcp.gemini")
        );
    }

    @Test
    void shouldUseIsStreamKeyWhenStreaming() {
        ChatOptions chatOptions = ChatOptions.builder().model("mistral").build();
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Hi")), chatOptions))
                .provider(AiProvider.SPRING_AI.value())
                .streaming(true)
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(OpenLitAttributes.GEN_AI_REQUEST_IS_STREAM, "true")
        );
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiIncubatingAttributes.GEN_AI_REQUEST_STREAM.getKey()));
    }

    @Test
    void shouldNotIncludeIsStreamWhenNotStreaming() {
        ChatModelObservationContext context = createContext("mistral");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(OpenLitAttributes.GEN_AI_REQUEST_IS_STREAM));
    }

    @Test
    void shouldHaveHighCardinalityKeyValuesWithResponse() {
        ChatModelObservationContext context = createContext("mistral");
        setResponse(context, "mistral-42", "Spring AI is great!", "stop");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_RESPONSE_FINISH_REASONS.getKey(), """
                        ["stop"]"""),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_RESPONSE_ID.getKey(), "resp-1"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey(), "1000"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(), "500")
        );
    }

    @Test
    void shouldIncludeToolDefinitionsWhenEnabled() throws JSONException {
        properties.setCaptureToolDefinitions(true);

        ToolDefinition weatherTool = ToolDefinition.builder()
                .name("get_weather")
                .description("Get weather")
                .inputSchema("""
                        {"type": "object", "properties": {"location": {"type": "string"}}}""")
                .build();

        ToolCallingChatOptions chatOptions = ToolCallingChatOptions.builder()
                .model("mistral")
                .toolCallbacks(new TestToolCallback(weatherTool))
                .build();

        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Weather?")), chatOptions))
                .provider(AiProvider.SPRING_AI.value())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        String toolDefs = findKeyValue(keyValues, GenAiAttributes.GEN_AI_TOOL_DEFINITIONS.getKey());
        JSONAssert.assertEquals("""
                [{"type": "function", "name": "get_weather", "description": "Get weather",
                  "parameters": {"type": "object", "properties": {"location": {"type": "string"}}}}]""",
                toolDefs, JSONCompareMode.STRICT);
    }

    @Test
    void shouldNotIncludeContentWhenCaptureContentIsNone() {
        ChatModelObservationContext context = createContext("mistral");
        setResponse(context, "mistral-42", "Hello", "stop");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).startsWith(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey()));
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).startsWith(GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey()));
    }

    @Test
    void shouldIncludeContentWhenCaptureContentIsSpanAttributes() throws JSONException {
        properties.setCaptureMessageContent(true);
        ChatModelObservationContext context = createContextWithMessages(
                List.of(new SystemMessage("Be helpful"), new UserMessage("Hi")),
                "mistral"
        );
        setResponse(context, "mistral-42", "Hello!", "stop");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);

        String inputJson = findKeyValue(keyValues, GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey());
        JSONAssert.assertEquals("""
                [
                  {"role": "system", "parts": [{"type": "text", "content": "Be helpful"}]},
                  {"role": "user", "parts": [{"type": "text", "content": "Hi"}]}
                ]""", inputJson, JSONCompareMode.STRICT);

        String outputJson = findKeyValue(keyValues, GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey());
        JSONAssert.assertEquals("""
                [
                  {"role": "assistant", "parts": [{"type": "text", "content": "Hello!"}], "finish_reason": "stop"}
                ]""", outputJson, JSONCompareMode.STRICT);
    }

    @Test
    void shouldRecordContentOnSpanAttributesWhateverTheDestination() {
        properties.setFlavor(GenAiConventionFlavor.OPENLIT);
        properties.setCaptureMessageContent(true);
        properties.setInferenceContentDestination(OpenTelemetryAiConventionsProperties.InferenceContentDestination.SPAN_EVENTS);
        ChatModelObservationContext context = createContext("mistral");
        setResponse(context, "mistral-42", "Hello!", "stop");

        assertThat(convention.getHighCardinalityKeyValues(context))
                .anySatisfy(keyValue -> assertThat(keyValue.getKey()).isEqualTo(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey()))
                .anySatisfy(keyValue -> assertThat(keyValue.getKey()).isEqualTo(GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey()));
    }

    @Test
    void shouldHaveOutputTypeJsonWhenStructuredOutputOptionsWithSchema() {
        ChatOptions chatOptions = StructuredOutputChatOptions.builder()
                .outputSchema("""
                {"type": "object", "properties": {"answer": {"type": "string"}}}""")
                .build();
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Hi")), chatOptions))
                .provider(AiProvider.SPRING_AI.value())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(),
                        GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.JSON));
    }

    // Helpers

    private ChatModelObservationContext createContext(String model) {
        ChatOptions chatOptions = ChatOptions.builder().model(model).build();
        Prompt prompt = Prompt.builder().content("Hey").chatOptions(chatOptions).build();
        return ChatModelObservationContext.builder()
                .prompt(prompt)
                .provider(AiProvider.SPRING_AI.value())
                .build();
    }

    private ChatModelObservationContext createContextWithMessages(List<Message> messages, String model) {
        ChatOptions chatOptions = ChatOptions.builder().model(model).build();
        return ChatModelObservationContext.builder()
                .prompt(new Prompt(messages, chatOptions))
                .provider(AiProvider.SPRING_AI.value())
                .build();
    }

    private void setResponse(ChatModelObservationContext context, String model, String content, String finishReason) {
        ChatResponse response = ChatResponse.builder()
                .metadata(ChatResponseMetadata.builder()
                        .id("resp-1")
                        .model(model)
                        .usage(new TestUsage())
                        .build())
                .generations(List.of(new Generation(
                        AssistantMessage.builder().content(content).build(),
                        ChatGenerationMetadata.builder().finishReason(finishReason).build())))
                .build();
        context.setResponse(response);
    }

    private String findKeyValue(KeyValues keyValues, String key) {
        return keyValues.stream()
                .filter(kv -> Objects.equals(kv.getKey(), key))
                .findFirst()
                .map(KeyValue::getValue)
                .orElseThrow(() -> new AssertionError("Key not found: " + key));
    }

    static class TestUsage implements Usage {
        @Override
        @NonNull
        public Integer getPromptTokens() { return 1000; }
        @Override
        @NonNull
        public Integer getCompletionTokens() { return 500; }
        @Override
        @NonNull
        public Integer getTotalTokens() { return 1500; }
        @Override
        public Long getCacheWriteInputTokens() { return 1000L; }
        @Override
        public Long getCacheReadInputTokens() { return 500L; }
        @Override
        public Map<String, Integer> getNativeUsage() {
            Map<String, Integer> usage = new HashMap<>();
            usage.put("promptTokens", 1000);
            usage.put("completionTokens", 500);
            usage.put("totalTokens", 1500);
            return usage;
        }
    }

    private static final class TestToolCallback implements ToolCallback {
        private final ToolDefinition toolDefinition;
        private TestToolCallback(ToolDefinition toolDefinition) {
            this.toolDefinition = toolDefinition;
        }
        @Override
        @NonNull
        public ToolDefinition getToolDefinition() { return toolDefinition; }
        @Override
        @NonNull
        public String call(@NonNull String toolInput) { return ""; }
    }

}
