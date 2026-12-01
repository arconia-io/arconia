package io.arconia.observation.opentelemetry.ai.opentelemetry;

import com.openai.models.audio.transcriptions.Transcription;
import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.audio.transcription.AudioTranscription;
import org.springframework.ai.audio.transcription.AudioTranscriptionOptions;
import org.springframework.ai.audio.transcription.AudioTranscriptionPrompt;
import org.springframework.ai.audio.transcription.AudioTranscriptionResponse;
import org.springframework.ai.audio.transcription.AudioTranscriptionResponseMetadata;
import org.springframework.ai.audio.transcription.observation.TranscriptionModelObservationContext;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.observation.conventions.AiProvider;
import org.springframework.ai.openai.OpenAiAudioTranscriptionOptions;
import org.springframework.ai.openai.metadata.OpenAiAudioTranscriptionResponseMetadata;
import org.springframework.boot.test.json.BasicJsonTester;
import org.springframework.core.io.ByteArrayResource;

import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties.InferenceContentDestination;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryTranscriptionModelObservationConvention}.
 */
class OpenTelemetryTranscriptionModelObservationConventionTests {

    private final BasicJsonTester json = new BasicJsonTester(getClass());

    private final OpenTelemetryAiConventionsProperties properties = new OpenTelemetryAiConventionsProperties();

    private final OpenTelemetryTranscriptionModelObservationConvention convention =
            new OpenTelemetryTranscriptionModelObservationConvention(properties);

    @Test
    void shouldHaveName() {
        assertThat(convention.getName()).isEqualTo(GenAiIncubatingMetrics.GEN_AI_CLIENT_OPERATION_DURATION_NAME);
    }

    @Test
    void contextualNameWhenModelIsDefined() {
        assertThat(convention.getContextualName(createContext("whisper-1", false))).isEqualTo("transcription whisper-1");
    }

    @Test
    void contextualNameWhenModelIsNotDefined() {
        assertThat(convention.getContextualName(createContext(null, false))).isEqualTo("transcription");
    }

    @Test
    void shouldHaveLowCardinalityKeyValues() {
        assertThat(convention.getLowCardinalityKeyValues(createContext("whisper-1", false))).containsExactlyInAnyOrder(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "transcription"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "openai"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey(), "whisper-1"));
    }

    @Test
    void shouldOmitRequestModelWhenNotAvailable() {
        assertThat(convention.getLowCardinalityKeyValues(createContext(null, false)))
                .noneMatch(keyValue -> KeyValue.NONE_VALUE.equals(keyValue.getValue()))
                .extracting(KeyValue::getKey)
                .doesNotContain(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey());
    }

    @Test
    void shouldHaveHighCardinalityKeyValues() {
        assertThat(convention.getHighCardinalityKeyValues(createContext("whisper-1", false))).containsExactly(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(), "text"));
    }

    @Test
    void shouldHaveTemperatureFromProviderOptions() {
        TranscriptionModelObservationContext context = TranscriptionModelObservationContext.builder()
                .prompt(new AudioTranscriptionPrompt(new ByteArrayResource(new byte[] { 1, 2, 3 }),
                        OpenAiAudioTranscriptionOptions.builder().model("whisper-1").temperature(0.2f).build()))
                .provider(AiProvider.OPENAI.value())
                .build();

        assertThat(convention.getHighCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_TEMPERATURE.getKey(), "0.2"));
    }

    @Test
    void shouldHaveTokenUsageFromProviderMetadata() {
        TranscriptionModelObservationContext context = createContext("gpt-4o-transcribe", false);
        context.setResponse(createOpenAiResponse(120, 30, 150));

        assertThat(convention.getHighCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey(), "120"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(), "30"));
    }

    @Test
    void shouldHaveTokenUsageFromGenericMetadata() {
        TranscriptionModelObservationContext context = createContext("whisper-1", false);
        context.setResponse(createResponse(new DefaultUsage(30, 12, 42)));

        assertThat(convention.getHighCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey(), "30"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(), "12"));
    }

    @Test
    void shouldRecordStreaming() {
        assertThat(convention.getHighCardinalityKeyValues(createContext("whisper-1", true))).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_STREAM.getKey(), "true"));
    }

    @Test
    void shouldNotCaptureTranscriptByDefault() {
        TranscriptionModelObservationContext context = createContext("whisper-1", false);
        context.setResponse(createResponse(new EmptyUsage()));

        assertThat(convention.getHighCardinalityKeyValues(context)).extracting(KeyValue::getKey)
                .doesNotContain(GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey());
    }

    @Test
    void shouldCaptureTranscriptAsOutputMessage() {
        properties.setCaptureMessageContent(true);
        TranscriptionModelObservationContext context = createContext("whisper-1", false);
        context.setResponse(createResponse(new EmptyUsage()));

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);

        assertThat(json.from(keyValue(keyValues, GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey()))).isStrictlyEqualToJson("""
                [{"role": "assistant", "parts": [{"type": "text", "content": "Welcome to Arconia"}], "finish_reason": "stop"}]
                """);
    }

    @Test
    void shouldNotCaptureTranscriptWithoutResponse() {
        properties.setCaptureMessageContent(true);

        assertThat(convention.getHighCardinalityKeyValues(createContext("whisper-1", false))).extracting(KeyValue::getKey)
                .doesNotContain(GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey());
    }

    @Test
    void shouldNotCaptureTranscriptWhenContentGoesToEvents() {
        properties.setCaptureMessageContent(true);
        properties.setInferenceContentDestination(InferenceContentDestination.SPAN_EVENTS);
        TranscriptionModelObservationContext context = createContext("whisper-1", false);
        context.setResponse(createResponse(new EmptyUsage()));

        assertThat(convention.getHighCardinalityKeyValues(context)).extracting(KeyValue::getKey)
                .doesNotContain(GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey());
    }

    // Helpers

    private static String keyValue(KeyValues keyValues, String key) {
        return keyValues.stream()
                .filter(keyValue -> keyValue.getKey().equals(key))
                .map(KeyValue::getValue)
                .findFirst()
                .orElseThrow();
    }

    static TranscriptionModelObservationContext createContext(@Nullable String model, boolean streaming) {
        AudioTranscriptionOptions options = model != null ? () -> model : null;
        return TranscriptionModelObservationContext.builder()
                .prompt(new AudioTranscriptionPrompt(new ByteArrayResource(new byte[] { 1, 2, 3 }), options))
                .provider(AiProvider.OPENAI.value())
                .streaming(streaming)
                .build();
    }

    static AudioTranscriptionResponse createOpenAiResponse(long inputTokens, long outputTokens, long totalTokens) {
        Transcription.Usage nativeUsage = Transcription.Usage.ofTokens(Transcription.Usage.Tokens.builder()
                .inputTokens(inputTokens)
                .outputTokens(outputTokens)
                .totalTokens(totalTokens)
                .build());
        return new AudioTranscriptionResponse(new AudioTranscription("Welcome to Arconia"),
                new OpenAiAudioTranscriptionResponseMetadata(null, null, nativeUsage, null, null));
    }

    static AudioTranscriptionResponse createResponse(Usage usage) {
        AudioTranscriptionResponseMetadata metadata = new AudioTranscriptionResponseMetadata();
        metadata.setUsage(usage);
        return new AudioTranscriptionResponse(new AudioTranscription("Welcome to Arconia"), metadata);
    }

}
