package io.arconia.observation.opentelemetry.ai.langsmith;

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
 * Unit tests for {@link LangSmithTranscriptionModelObservationConvention}.
 */
class LangSmithTranscriptionModelObservationConventionTests {

    private final LangSmithTranscriptionModelObservationConvention convention =
            new LangSmithTranscriptionModelObservationConvention(new OpenTelemetryAiConventionsProperties());

    @Test
    void shouldHaveLowCardinalityKeyValues() {
        assertThat(convention.getLowCardinalityKeyValues(createContext())).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "transcription"),
                KeyValue.of(LangSmithAttributes.GEN_AI_SYSTEM, "openai"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey(), "whisper-1"))
                .extracting(KeyValue::getKey)
                .doesNotContain(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey());
    }

    @Test
    void shouldHaveSpanKindAsHighCardinalityKeyValue() {
        assertThat(convention.getHighCardinalityKeyValues(createContext())).contains(
                KeyValue.of(LangSmithAttributes.LANGSMITH_SPAN_KIND, "llm"));
    }

    private static TranscriptionModelObservationContext createContext() {
        return TranscriptionModelObservationContext.builder()
                .prompt(new AudioTranscriptionPrompt(new ByteArrayResource(new byte[] { 1, 2, 3 }), () -> "whisper-1"))
                .provider(AiProvider.OPENAI.value())
                .build();
    }

}
