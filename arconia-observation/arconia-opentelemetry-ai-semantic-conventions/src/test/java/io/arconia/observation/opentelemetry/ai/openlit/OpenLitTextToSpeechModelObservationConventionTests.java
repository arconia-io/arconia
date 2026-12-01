package io.arconia.observation.opentelemetry.ai.openlit;

import io.micrometer.common.KeyValue;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.junit.jupiter.api.Test;
import org.springframework.ai.audio.tts.DefaultTextToSpeechOptions;
import org.springframework.ai.audio.tts.TextToSpeechPrompt;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelObservationContext;
import org.springframework.ai.observation.conventions.AiProvider;

import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenLitTextToSpeechModelObservationConvention}.
 */
class OpenLitTextToSpeechModelObservationConventionTests {

    private final OpenLitTextToSpeechModelObservationConvention convention =
            new OpenLitTextToSpeechModelObservationConvention(new OpenTelemetryAiConventionsProperties());

    @Test
    void shouldNameOperationAudio() {
        TextToSpeechModelObservationContext context = createContext(AiProvider.OPENAI, false);

        assertThat(convention.getContextualName(context)).isEqualTo("audio gpt-4o-mini-tts");
        assertThat(convention.getLowCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "audio"));
    }

    @Test
    void shouldUseOpenLitProviderName() {
        assertThat(convention.getLowCardinalityKeyValues(createContext(AiProvider.GOOGLE_GENAI_AI, false))).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "gcp.gemini"));
    }

    @Test
    void shouldRecordAudioSettingsUnderOpenLitKeys() {
        assertThat(convention.getHighCardinalityKeyValues(createContext(AiProvider.OPENAI, true)))
                .contains(
                        KeyValue.of("gen_ai.request.audio_voice", "alloy"),
                        KeyValue.of("gen_ai.request.audio_response_format", "mp3"),
                        KeyValue.of("gen_ai.request.audio_speed", "1.25"),
                        KeyValue.of("gen_ai.request.is_stream", "true"))
                .extracting(KeyValue::getKey)
                .doesNotContain("gen_ai.request.audio.voice", "gen_ai.request.audio.response_format",
                        "gen_ai.request.audio.speed", "gen_ai.request.stream");
    }

    private static TextToSpeechModelObservationContext createContext(AiProvider provider, boolean streaming) {
        return TextToSpeechModelObservationContext.builder()
                .prompt(new TextToSpeechPrompt("Welcome to Arconia", DefaultTextToSpeechOptions.builder()
                        .model("gpt-4o-mini-tts")
                        .voice("alloy")
                        .format("mp3")
                        .speed(1.25)
                        .build()))
                .provider(provider.value())
                .streaming(streaming)
                .build();
    }

}
