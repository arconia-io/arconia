package io.arconia.observation.opentelemetry.ai.openlit;

import io.micrometer.common.KeyValue;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.junit.jupiter.api.Test;
import org.springframework.ai.audio.transcription.AudioTranscriptionPrompt;
import org.springframework.ai.audio.transcription.observation.TranscriptionModelObservationContext;
import org.springframework.ai.observation.conventions.AiProvider;
import org.springframework.core.io.ByteArrayResource;

import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenLitTranscriptionModelObservationConvention}.
 */
class OpenLitTranscriptionModelObservationConventionTests {

    private final OpenLitTranscriptionModelObservationConvention convention =
            new OpenLitTranscriptionModelObservationConvention(new OpenTelemetryAiConventionsProperties());

    @Test
    void shouldNameOperationSpeechToText() {
        TranscriptionModelObservationContext context = createContext(AiProvider.OPENAI, false);

        assertThat(convention.getContextualName(context)).isEqualTo("speech_to_text whisper-1");
        assertThat(convention.getLowCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "speech_to_text"));
    }

    @Test
    void shouldUseOpenLitProviderName() {
        assertThat(convention.getLowCardinalityKeyValues(createContext(AiProvider.GOOGLE_GENAI_AI, false))).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "gcp.gemini"));
    }

    @Test
    void shouldRecordStreamingUnderOpenLitKey() {
        assertThat(convention.getHighCardinalityKeyValues(createContext(AiProvider.OPENAI, true)))
                .contains(KeyValue.of("gen_ai.request.is_stream", "true"))
                .extracting(KeyValue::getKey)
                .doesNotContain("gen_ai.request.stream");
    }

    private static TranscriptionModelObservationContext createContext(AiProvider provider, boolean streaming) {
        return TranscriptionModelObservationContext.builder()
                .prompt(new AudioTranscriptionPrompt(new ByteArrayResource(new byte[] { 1, 2, 3 }), () -> "whisper-1"))
                .provider(provider.value())
                .streaming(streaming)
                .build();
    }

}
