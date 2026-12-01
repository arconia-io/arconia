package io.arconia.observation.opentelemetry.ai.langsmith;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.openai.models.completions.CompletionUsage;
import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.json.JSONException;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.messages.part.OpaquePayload;
import org.springframework.ai.chat.messages.part.ReasoningPart;
import org.springframework.ai.chat.messages.part.TextPart;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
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
 * Unit tests for {@link LangSmithChatModelObservationConvention}.
 */
class LangSmithChatModelObservationConventionTests {

    private final OpenTelemetryAiConventionsProperties properties = new OpenTelemetryAiConventionsProperties();
    private final LangSmithChatModelObservationConvention convention =
            new LangSmithChatModelObservationConvention(properties);

    @Test
    void shouldHaveName() {
        assertThat(convention.getName())
                .isEqualTo("gen_ai.client.operation.duration");
    }

    @Test
    void contextualNameWhenModelIsDefined() {
        ChatModelObservationContext context = createContext("mistral");
        assertThat(convention.getContextualName(context)).isEqualTo("chat mistral");
    }

    @Test
    void contextualNameWhenModelIsNotDefined() {
        Prompt prompt = Prompt.builder().content("Hey").build();
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(prompt)
                .provider(AiProvider.SPRING_AI.value())
                .build();

        assertThat(convention.getContextualName(context)).isEqualTo("chat");
    }

    @Test
    void shouldHaveLowCardinalityKeyValues() {
        ChatModelObservationContext context = createContext("mistral");

        assertThat(convention.getLowCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "chat"),
                KeyValue.of(LangSmithAttributes.GEN_AI_SYSTEM, "spring_ai"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey(), "mistral")
        );
    }

    @Test
    void shouldHaveSpanMarkersAsHighCardinalityKeyValues() {
        ChatModelObservationContext context = createContext("mistral");

        assertThat(convention.getHighCardinalityKeyValues(context)).contains(
                KeyValue.of(LangSmithAttributes.LANGSMITH_SPAN_KIND, "llm")
        );
        assertThat(convention.getLowCardinalityKeyValues(context)).extracting(KeyValue::getKey)
                .doesNotContain(LangSmithAttributes.LANGSMITH_SPAN_KIND);
    }

    @Test
    void shouldHaveLowCardinalityKeyValuesWithResponse() {
        ChatModelObservationContext context = createContext("mistral");
        setResponse(context, "mistral-42", "Hello", "stop");

        assertThat(convention.getLowCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_RESPONSE_MODEL.getKey(), "mistral-42")
        );
    }

    @Test
    void shouldHaveHighCardinalityKeyValuesWithRequestParams() {
        ChatOptions chatOptions = ChatOptions.builder()
                .model("mistral")
                .maxTokens(1000)
                .temperature(0.7)
                .topP(0.9)
                .topK(40)
                .frequencyPenalty(0.5)
                .presencePenalty(0.3)
                .stopSequences(List.of("END"))
                .build();
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Hi")), chatOptions))
                .provider(AiProvider.SPRING_AI.value())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_FREQUENCY_PENALTY.getKey(), "0.5"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_MAX_TOKENS.getKey(), "1000"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_PRESENCE_PENALTY.getKey(), "0.3"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_STOP_SEQUENCES.getKey(), """
                        ["END"]"""),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_TEMPERATURE.getKey(), "0.7"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_TOP_K.getKey(), "40"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_TOP_P.getKey(), "0.9")
        );
    }

    @Test
    void shouldHaveHighCardinalityKeyValuesWithResponse() {
        ChatModelObservationContext context = createContext("mistral");
        setResponse(context, "mistral-42", "Spring AI is great!", "stop");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_RESPONSE_FINISH_REASONS.getKey(), """
                        ["stop"]"""),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_RESPONSE_ID.getKey(), "resp-1")
        );
    }

    @Test
    void shouldNotIncludeReasoningTokensInKeyValues() {
        ChatModelObservationContext context = createContext("gpt-5");
        context.setResponse(ChatResponse.builder()
                .metadata(ChatResponseMetadata.builder().model("gpt-5").usage(new DefaultUsage(10, 50, 60, CompletionUsage.builder()
                        .promptTokens(10)
                        .completionTokens(50)
                        .totalTokens(60)
                        .completionTokensDetails(CompletionUsage.CompletionTokensDetails.builder().reasoningTokens(32).build())
                        .build())).build())
                .generations(List.of(new Generation(AssistantMessage.builder().content("Hello").build())))
                .build());

        assertThat(convention.getHighCardinalityKeyValues(context)).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiIncubatingAttributes.GEN_AI_USAGE_REASONING_OUTPUT_TOKENS.getKey()));
    }

    @Test
    void shouldNotIncludeUsageTokensInKeyValues() {
        ChatModelObservationContext context = createContext("mistral");
        setResponse(context, "mistral-42", "Hello", "stop");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey()));
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey()));
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS.getKey()));
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiIncubatingAttributes.GEN_AI_USAGE_CACHE_READ_INPUT_TOKENS.getKey()));
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiIncubatingAttributes.GEN_AI_USAGE_CACHE_CREATION_INPUT_TOKENS.getKey()));
    }

    @Test
    void shouldIncludeContentAsPromptAndCompletionWhenEnabled() throws JSONException {
        properties.setCaptureMessageContent(true);
        AssistantMessage toolCallMessage = AssistantMessage.builder()
                .content("")
                .toolCalls(List.of(new AssistantMessage.ToolCall("call-1", "function", "weather", "{\"city\":\"Rome\"}")))
                .build();
        ToolResponseMessage toolResponseMessage = ToolResponseMessage.builder()
                .responses(List.of(new ToolResponseMessage.ToolResponse("call-1", "weather", "sunny")))
                .build();
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new SystemMessage("Be brief"), new UserMessage("Weather in Rome?"),
                        toolCallMessage, toolResponseMessage), ChatOptions.builder().model("mistral").build()))
                .provider(AiProvider.SPRING_AI.value())
                .build();
        setResponse(context, "mistral-42", "It's sunny", "stop");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        // The assistant and tool messages of the conversation are inputs of the run.
        JSONAssert.assertEquals("""
                {"messages": [
                  {"role": "system", "content": "Be brief"},
                  {"role": "user", "content": "Weather in Rome?"},
                  {"role": "assistant", "content": "", "tool_calls": [
                    {"id": "call-1", "name": "weather", "args": {"city": "Rome"}, "type": "tool_call"}
                  ]},
                  {"role": "tool", "tool_call_id": "call-1", "name": "weather", "content": "sunny"}
                ]}""", findKeyValue(keyValues, LangSmithAttributes.GEN_AI_PROMPT), JSONCompareMode.STRICT);
        JSONAssert.assertEquals("""
                {"messages": [{"role": "assistant", "content": "It's sunny"}]}""",
                findKeyValue(keyValues, LangSmithAttributes.GEN_AI_COMPLETION), JSONCompareMode.STRICT);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey()));
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey()));
    }

    @Test
    void shouldRecordReasoningAsContentBlocks() throws JSONException {
        properties.setCaptureMessageContent(true);
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Capital of France?")), ChatOptions.builder().model("mistral").build()))
                .provider(AiProvider.SPRING_AI.value())
                .build();
        AssistantMessage answer = AssistantMessage.builder()
                .parts(List.of(
                        new ReasoningPart(null, null, new OpaquePayload("anthropic", "signature", "abc"), Map.of()),
                        ReasoningPart.of("The user asks about France."),
                        TextPart.of("Paris.")))
                .build();
        context.setResponse(ChatResponse.builder().generations(List.of(new Generation(answer))).build());

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);

        JSONAssert.assertEquals("""
                {"messages": [{"role": "assistant", "content": [
                  {"type": "reasoning", "text": "The user asks about France."},
                  {"type": "text", "text": "Paris."}
                ]}]}""", findKeyValue(keyValues, LangSmithAttributes.GEN_AI_COMPLETION), JSONCompareMode.STRICT);
    }

    @Test
    void shouldRecordContentOnSpanAttributesWhateverTheDestination() {
        properties.setFlavor(GenAiConventionFlavor.LANGSMITH);
        properties.setCaptureMessageContent(true);
        properties.setInferenceContentDestination(OpenTelemetryAiConventionsProperties.InferenceContentDestination.LOG_EVENTS);
        ChatModelObservationContext context = createContext("mistral");
        setResponse(context, "mistral-42", "Hello!", "stop");

        assertThat(convention.getHighCardinalityKeyValues(context)).extracting(KeyValue::getKey)
                .contains(LangSmithAttributes.GEN_AI_PROMPT, LangSmithAttributes.GEN_AI_COMPLETION);
    }

    @Test
    void shouldNotIncludeContentWhenDisabled() {
        properties.setCaptureMessageContent(false);
        ChatModelObservationContext context = createContext("mistral");
        setResponse(context, "mistral-42", "Hello", "stop");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(LangSmithAttributes.GEN_AI_PROMPT));
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(LangSmithAttributes.GEN_AI_COMPLETION));
    }

    @Test
    void shouldNotIncludeToolDefinitionsWhenDisabled() {
        properties.setCaptureToolDefinitions(false);

        ToolCallingChatOptions chatOptions = ToolCallingChatOptions.builder()
                .model("mistral")
                .toolCallbacks(new TestToolCallback(ToolDefinition.builder()
                        .name("something")
                        .description("something")
                        .inputSchema("{}")
                        .build()))
                .build();

        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Weather?")), chatOptions))
                .provider(AiProvider.SPRING_AI.value())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(LangSmithAttributes.TOOLS));
        assertThat(keyValues).anySatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo("spring.ai.model.request.tool.names"));
    }

    @Test
    void shouldNotIncludeToolDefinitionsWhenToolCallbacksAreNull() {
        properties.setCaptureToolDefinitions(true);

        ToolCallingChatOptions chatOptions = ToolCallingChatOptions.builder()
                .model("mistral")
                .toolCallbacks((List<ToolCallback>) null)
                .build();

        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Weather?")), chatOptions))
                .provider(AiProvider.SPRING_AI.value())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(LangSmithAttributes.TOOLS));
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
        String toolDefs = findKeyValue(keyValues, LangSmithAttributes.TOOLS);
        JSONAssert.assertEquals("""
                [{"type": "function", "name": "get_weather", "description": "Get weather",
                  "parameters": {"type": "object", "properties": {"location": {"type": "string"}}}}]""",
                toolDefs, JSONCompareMode.STRICT);
    }

    @Test
    void shouldIncludeStreamAttributeWhenStreaming() {
        ChatOptions chatOptions = ChatOptions.builder().model("mistral").build();
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Hi")), chatOptions))
                .provider(AiProvider.SPRING_AI.value())
                .streaming(true)
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_STREAM.getKey(), "true")
        );
    }

    @Test
    void shouldNotIncludeStreamAttributeWhenNotStreaming() {
        ChatModelObservationContext context = createContext("mistral");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiIncubatingAttributes.GEN_AI_REQUEST_STREAM.getKey()));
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

    @Test
    void shouldHaveOutputTypeTextWhenStructuredOutputOptionsWithoutSchema() {
        ChatOptions chatOptions = StructuredOutputChatOptions.builder()
                .outputSchema(null)
                .build();
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Hi")), chatOptions))
                .provider(AiProvider.SPRING_AI.value())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(),
                        GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.TEXT));
    }

    @Test
    void shouldHaveOutputTypeTextWhenNotStructuredOutputOptions() {
        ChatModelObservationContext context = createContext("mistral");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(),
                        GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.TEXT));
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
            usage.put("cacheWriteInputTokens", 1000);
            usage.put("cacheReadInputTokens", 500);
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
