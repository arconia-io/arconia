package io.arconia.observation.opentelemetry.ai.opentelemetry;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.google.genai.types.GenerateContentResponseUsageMetadata;
import com.openai.models.completions.CompletionUsage;
import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;
import io.opentelemetry.semconv.incubating.OpenaiIncubatingAttributes;

import org.json.JSONException;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.google.genai.metadata.GoogleGenAiUsage;
import org.springframework.ai.mistralai.MistralAiChatOptions;
import org.springframework.ai.mistralai.api.MistralAiApi;
import org.springframework.ai.model.tool.StructuredOutputChatOptions;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.observation.conventions.AiProvider;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.GenAiConventionFlavor;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryChatModelObservationConvention}.
 */
class OpenTelemetryChatModelObservationConventionTests {

    private final OpenTelemetryAiConventionsProperties properties = new OpenTelemetryAiConventionsProperties();
    private final OpenTelemetryChatModelObservationConvention convention =
            new OpenTelemetryChatModelObservationConvention(properties);

    @Test
    void shouldHaveName() {
        assertThat(convention.getName())
                .isEqualTo(GenAiIncubatingMetrics.GEN_AI_CLIENT_OPERATION_DURATION_NAME);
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
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "spring_ai"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey(), "mistral")
        );
    }

    @Test
    void shouldOmitModelsWhenNotAvailable() {
        Prompt prompt = Prompt.builder().content("Hey").build();
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(prompt)
                .provider(AiProvider.SPRING_AI.value())
                .build();

        assertThat(convention.getLowCardinalityKeyValues(context))
                .noneMatch(keyValue -> KeyValue.NONE_VALUE.equals(keyValue.getValue()))
                .noneMatch(keyValue -> keyValue.getKey().equals(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey()))
                .noneMatch(keyValue -> keyValue.getKey().equals(GenAiIncubatingAttributes.GEN_AI_RESPONSE_MODEL.getKey()));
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
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_RESPONSE_ID.getKey(), "resp-1"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_CACHE_CREATION_INPUT_TOKENS.getKey(), "1000"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_CACHE_READ_INPUT_TOKENS.getKey(), "500"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey(), "1000"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(), "500"),
                KeyValue.of("gen_ai.usage.total_tokens", "1500")
        );
    }

    @Test
    void shouldNotHaveUsageKeyValuesWhenUsageIsNotReported() {
        // Spring AI falls back to EmptyUsage when the provider doesn't report the usage, whose zeros aren't counts.
        ChatModelObservationContext context = createContext("mistral");
        context.setResponse(ChatResponse.builder()
                .metadata(ChatResponseMetadata.builder().id("resp-1").model("mistral-42").build())
                .generations(List.of(new Generation(AssistantMessage.builder().content("Spring AI is great!").build())))
                .build());

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).extracting(KeyValue::getKey).doesNotContain(
                GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey(),
                GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(),
                "gen_ai.usage.total_tokens");
    }

    @Test
    void shouldNormalizeFinishReasons() {
        ChatModelObservationContext context = createContext("gpt-5");
        setResponse(context, "gpt-5", "Calling a tool", "TOOL_CALLS");

        assertThat(convention.getHighCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_RESPONSE_FINISH_REASONS.getKey(), """
                        ["tool_call"]"""));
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
                assertThat(kv.getKey()).isEqualTo(GenAiAttributes.GEN_AI_TOOL_DEFINITIONS.getKey()));
        // The tool names Spring AI records by default stay, since they aren't content.
        assertThat(keyValues).contains(KeyValue.of("spring.ai.model.request.tool.names", "[\"something\"]"));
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
                assertThat(kv.getKey()).isEqualTo(GenAiAttributes.GEN_AI_TOOL_DEFINITIONS.getKey()));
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
    void shouldNotFailObservationOnMalformedContent() {
        properties.setCaptureMessageContent(true);
        properties.setCaptureToolDefinitions(true);

        ToolDefinition weatherTool = ToolDefinition.builder()
                .name("get_weather")
                .description("Get weather")
                .inputSchema("location: string")
                .build();
        ToolCallingChatOptions chatOptions = ToolCallingChatOptions.builder()
                .model("mistral")
                .toolCallbacks(new TestToolCallback(weatherTool))
                .build();
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Weather?")), chatOptions))
                .provider(AiProvider.SPRING_AI.value())
                .build();
        context.setResponse(ChatResponse.builder()
                .generations(List.of(new Generation(AssistantMessage.builder()
                        .toolCalls(List.of(new AssistantMessage.ToolCall("call_1", "function", "get_weather", "{\"location\":\"Par")))
                        .build())))
                .build());

        ObservationRegistry registry = ObservationRegistry.create();
        registry.observationConfig().observationHandler(observationContext -> true);

        Observation.createNotStarted(convention, () -> context, registry).observe(() -> {});

        assertThat(findKeyValue(context.getHighCardinalityKeyValues(), GenAiAttributes.GEN_AI_TOOL_DEFINITIONS.getKey()))
                .contains("\"parameters\":\"location: string\"");
        assertThat(findKeyValue(context.getHighCardinalityKeyValues(), GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey()))
                .contains("\"arguments\":\"{\\\"location\\\":\\\"Par\"");
    }

    @Test
    void shouldRecordContentOnSpanAttributesForOtherFlavorsWhateverTheDestination() {
        properties.setFlavor(GenAiConventionFlavor.LANGFUSE);
        properties.setInferenceContentDestination(OpenTelemetryAiConventionsProperties.InferenceContentDestination.LOG_EVENTS);
        ChatModelObservationContext context = ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Hello")), ChatOptions.builder().model("mistral").build()))
                .provider(AiProvider.SPRING_AI.value())
                .build();
        context.setResponse(ChatResponse.builder()
                .generations(List.of(new Generation(AssistantMessage.builder().content("Hi!").build())))
                .build());

        assertThat(convention.getHighCardinalityKeyValues(context))
                .anySatisfy(keyValue -> assertThat(keyValue.getKey()).isEqualTo(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey()))
                .anySatisfy(keyValue -> assertThat(keyValue.getKey()).isEqualTo(GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey()));
    }

    @Test
    void shouldNotIncludeToolDefinitionsWhenDestinationIsNotSpanAttributes() {
        properties.setCaptureToolDefinitions(true);
        properties.setInferenceContentDestination(OpenTelemetryAiConventionsProperties.InferenceContentDestination.LOG_EVENTS);

        ToolDefinition weatherTool = ToolDefinition.builder()
                .name("get_weather")
                .description("Get weather")
                .inputSchema("{}")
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
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiAttributes.GEN_AI_TOOL_DEFINITIONS.getKey()));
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
    void shouldNotIncludeContentWhenCaptureMessageContentIsDisabled() {
        ChatModelObservationContext context = createContext("mistral");
        setResponse(context, "mistral-42", "Hello", "stop");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).startsWith(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey()));
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).startsWith(GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey()));
    }

    @Test
    void shouldIncludeContentWhenCaptureMessageContentIsEnabled() throws JSONException {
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
    void shouldNotIncludeContentWhenDestinationIsSpanEvents() {
        properties.setCaptureMessageContent(true);
        properties.setInferenceContentDestination(OpenTelemetryAiConventionsProperties.InferenceContentDestination.SPAN_EVENTS);
        ChatModelObservationContext context = createContext("mistral");
        setResponse(context, "mistral-42", "Hello", "stop");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).startsWith(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey()));
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).startsWith(GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey()));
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

    @Test
    void shouldHaveOutputTypeJsonWhenProviderOptionsAskForJsonWithoutSchema() {
        ChatOptions chatOptions = MistralAiChatOptions.builder()
                .responseFormat(MistralAiApi.ChatCompletionRequest.ResponseFormat.jsonObject())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(createContext(chatOptions));

        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(),
                        GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.JSON));
    }

    @Test
    void shouldHaveOutputTypeSpeechWhenProviderOptionsAskForAudio() {
        ChatOptions chatOptions = OpenAiChatOptions.builder().outputModalities(List.of("text", "audio")).build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(createContext(chatOptions));

        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(),
                        GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.SPEECH));
    }

    @Test
    void shouldHaveSeedAndChoiceCountFromProviderOptions() {
        ChatOptions chatOptions = OpenAiChatOptions.builder().seed(42).n(3).build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(createContext(chatOptions));

        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_SEED.getKey(), "42"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_CHOICE_COUNT.getKey(), "3"));
    }

    @Test
    void shouldNotHaveChoiceCountWhenItIsOne() {
        ChatOptions chatOptions = OpenAiChatOptions.builder().n(1).build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(createContext(chatOptions));

        assertThat(keyValues).noneMatch(keyValue ->
                keyValue.getKey().equals(GenAiIncubatingAttributes.GEN_AI_REQUEST_CHOICE_COUNT.getKey()));
    }

    @Test
    void shouldNotHaveSeedOrChoiceCountWithGenericOptions() {
        KeyValues keyValues = convention.getHighCardinalityKeyValues(createContext("mistral"));

        assertThat(keyValues).noneMatch(keyValue ->
                keyValue.getKey().equals(GenAiIncubatingAttributes.GEN_AI_REQUEST_SEED.getKey())
                        || keyValue.getKey().equals(GenAiIncubatingAttributes.GEN_AI_REQUEST_CHOICE_COUNT.getKey()));
    }

    @Test
    void shouldHaveReasoningTokensFromProviderUsage() {
        ChatModelObservationContext context = createContext("gpt-5");
        setResponse(context, new DefaultUsage(10, 50, 60, CompletionUsage.builder()
                .promptTokens(10)
                .completionTokens(50)
                .totalTokens(60)
                .completionTokensDetails(CompletionUsage.CompletionTokensDetails.builder().reasoningTokens(32).build())
                .build()));

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);

        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(), "50"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_REASONING_OUTPUT_TOKENS.getKey(), "32"));
    }

    @Test
    void shouldCountReasoningTokensInOutputTokensWhenProviderLeavesThemOut() {
        ChatModelObservationContext context = createContext("gemini-3-flash");
        setResponse(context, GoogleGenAiUsage.from(GenerateContentResponseUsageMetadata.builder()
                .promptTokenCount(10)
                .candidatesTokenCount(20)
                .thoughtsTokenCount(15)
                .totalTokenCount(45)
                .build()));

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);

        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(), "35"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_REASONING_OUTPUT_TOKENS.getKey(), "15"));
    }

    @Test
    void shouldNotHaveReasoningTokensWithGenericUsage() {
        ChatModelObservationContext context = createContext("mistral");
        setResponse(context, "mistral-42", "Hello", "stop");

        assertThat(convention.getHighCardinalityKeyValues(context)).noneMatch(keyValue ->
                keyValue.getKey().equals(GenAiIncubatingAttributes.GEN_AI_USAGE_REASONING_OUTPUT_TOKENS.getKey()));
    }

    @Test
    void shouldHaveOpenAiAttributesForChatCompletions() {
        ChatModelObservationContext context = openAiContext(OpenAiChatOptions.builder().model("gpt-5").serviceTier("flex").build());

        assertThat(convention.getHighCardinalityKeyValues(context)).contains(
                KeyValue.of(OpenaiIncubatingAttributes.OPENAI_API_TYPE.getKey(), "chat_completions"),
                KeyValue.of(OpenaiIncubatingAttributes.OPENAI_REQUEST_SERVICE_TIER.getKey(), "flex"));
    }

    @Test
    void shouldHaveOpenAiAttributesForResponses() {
        ChatModelObservationContext context = openAiContext(OpenAiResponsesChatOptions.builder().model("gpt-5").build());

        assertThat(convention.getHighCardinalityKeyValues(context))
                .contains(KeyValue.of(OpenaiIncubatingAttributes.OPENAI_API_TYPE.getKey(), "responses"))
                .noneMatch(keyValue -> keyValue.getKey().equals(OpenaiIncubatingAttributes.OPENAI_REQUEST_SERVICE_TIER.getKey()));
    }

    @Test
    void shouldNotHaveAutoServiceTier() {
        ChatModelObservationContext context = openAiContext(OpenAiChatOptions.builder().model("gpt-5").serviceTier("auto").build());

        assertThat(convention.getHighCardinalityKeyValues(context)).noneMatch(keyValue ->
                keyValue.getKey().equals(OpenaiIncubatingAttributes.OPENAI_REQUEST_SERVICE_TIER.getKey()));
    }

    @Test
    void shouldNotHaveOpenAiAttributesForOtherProviders() {
        assertThat(convention.getHighCardinalityKeyValues(createContext("mistral"))).noneMatch(keyValue ->
                keyValue.getKey().startsWith("openai."));
    }

    // Helpers

    private ChatModelObservationContext openAiContext(ChatOptions chatOptions) {
        return ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Hi")), chatOptions))
                .provider(AiProvider.OPENAI.value())
                .build();
    }

    private void setResponse(ChatModelObservationContext context, Usage usage) {
        context.setResponse(ChatResponse.builder()
                .metadata(ChatResponseMetadata.builder().id("resp-1").model("gpt-5").usage(usage).build())
                .generations(List.of(new Generation(AssistantMessage.builder().content("Hello").build())))
                .build());
    }

    private ChatModelObservationContext createContext(ChatOptions chatOptions) {
        return ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Hi")), chatOptions))
                .provider(AiProvider.SPRING_AI.value())
                .build();
    }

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
