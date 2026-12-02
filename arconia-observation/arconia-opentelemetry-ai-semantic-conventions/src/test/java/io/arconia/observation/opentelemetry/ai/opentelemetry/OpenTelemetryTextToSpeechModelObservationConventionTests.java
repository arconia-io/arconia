package io.arconia.observation.opentelemetry.ai.opentelemetry;

import java.util.List;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.audio.tts.DefaultTextToSpeechOptions;
import org.springframework.ai.audio.tts.Speech;
import org.springframework.ai.audio.tts.TextToSpeechPrompt;
import org.springframework.ai.audio.tts.TextToSpeechResponse;
import org.springframework.ai.audio.tts.TextToSpeechResponseMetadata;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelObservationContext;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.observation.conventions.AiProvider;
import org.springframework.boot.test.json.BasicJsonTester;

import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties.InferenceContentDestination;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryTextToSpeechModelObservationConvention}.
 */
class OpenTelemetryTextToSpeechModelObservationConventionTests {

    private final BasicJsonTester json = new BasicJsonTester(getClass());

    private final OpenTelemetryAiConventionsProperties properties = new OpenTelemetryAiConventionsProperties();

    private final OpenTelemetryTextToSpeechModelObservationConvention convention =
            new OpenTelemetryTextToSpeechModelObservationConvention(properties);

    @Test
    void shouldHaveName() {
        assertThat(convention.getName()).isEqualTo(GenAiIncubatingMetrics.GEN_AI_CLIENT_OPERATION_DURATION_NAME);
    }

    @Test
    void contextualNameWhenModelIsDefined() {
        assertThat(convention.getContextualName(createContext("gpt-4o-mini-tts"))).isEqualTo("text_to_speech gpt-4o-mini-tts");
    }

    @Test
    void contextualNameWhenModelIsNotDefined() {
        assertThat(convention.getContextualName(createContext(null))).isEqualTo("text_to_speech");
    }

    @Test
    void shouldHaveLowCardinalityKeyValues() {
        assertThat(convention.getLowCardinalityKeyValues(createContext("gpt-4o-mini-tts"))).containsExactlyInAnyOrder(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "text_to_speech"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "openai"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey(), "gpt-4o-mini-tts"));
    }

    @Test
    void shouldOmitRequestModelWhenNotAvailable() {
        assertThat(convention.getLowCardinalityKeyValues(createContext(null)))
                .noneMatch(keyValue -> KeyValue.NONE_VALUE.equals(keyValue.getValue()))
                .extracting(KeyValue::getKey)
                .doesNotContain(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey());
    }

    @Test
    void shouldHaveHighCardinalityKeyValues() {
        assertThat(convention.getHighCardinalityKeyValues(createContext("gpt-4o-mini-tts"))).containsExactlyInAnyOrder(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(), "speech"),
                KeyValue.of("gen_ai.request.audio.voice", "alloy"),
                KeyValue.of("gen_ai.request.audio.response_format", "mp3"),
                KeyValue.of("gen_ai.request.audio.speed", "1.25"));
    }

    @Test
    void shouldHaveTokenUsageWhenReported() {
        TextToSpeechModelObservationContext context = createContext("gpt-4o-mini-tts");
        context.setResponse(createResponse(new DefaultUsage(30, 120, 150)));

        assertThat(convention.getHighCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey(), "30"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(), "120"));
    }

    @Test
    void shouldNotHaveTokenUsageWhenNotReported() {
        TextToSpeechModelObservationContext context = createContext("gpt-4o-mini-tts");
        context.setResponse(createResponse(new EmptyUsage()));

        assertThat(convention.getHighCardinalityKeyValues(context)).extracting(KeyValue::getKey).doesNotContain(
                GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey(),
                GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey());
    }

    @Test
    void shouldNotCaptureTextByDefault() {
        assertThat(convention.getHighCardinalityKeyValues(createContext("gpt-4o-mini-tts"))).extracting(KeyValue::getKey)
                .doesNotContain(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey());
    }

    @Test
    void shouldCaptureTextAsInputMessage() {
        properties.setCaptureMessageContent(true);

        KeyValues keyValues = convention.getHighCardinalityKeyValues(createContext("gpt-4o-mini-tts"));

        assertThat(json.from(keyValue(keyValues, GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey()))).isStrictlyEqualToJson("""
                [{"role": "user", "parts": [{"type": "text", "content": "Welcome to Arconia"}]}]
                """);
    }

    @Test
    void shouldNotCaptureTextWhenContentGoesToEvents() {
        properties.setCaptureMessageContent(true);
        properties.setInferenceContentDestination(InferenceContentDestination.LOG_EVENTS);

        assertThat(convention.getHighCardinalityKeyValues(createContext("gpt-4o-mini-tts"))).extracting(KeyValue::getKey)
                .doesNotContain(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey());
    }

    // Helpers

    private static String keyValue(KeyValues keyValues, String key) {
        return keyValues.stream()
                .filter(keyValue -> keyValue.getKey().equals(key))
                .map(KeyValue::getValue)
                .findFirst()
                .orElseThrow();
    }

    static TextToSpeechModelObservationContext createContext(@Nullable String model) {
        DefaultTextToSpeechOptions.Builder options = DefaultTextToSpeechOptions.builder()
                .voice("alloy")
                .format("mp3")
                .speed(1.25);
        if (model != null) {
            options.model(model);
        }
        return TextToSpeechModelObservationContext.builder()
                .prompt(new TextToSpeechPrompt("Welcome to Arconia", options.build()))
                .provider(AiProvider.OPENAI.value())
                .build();
    }

    static TextToSpeechResponse createResponse(Usage usage) {
        TextToSpeechResponseMetadata metadata = new TextToSpeechResponseMetadata();
        metadata.setUsage(usage);
        return new TextToSpeechResponse(List.of(new Speech(new byte[] { 1, 2, 3 })), metadata);
    }

}
