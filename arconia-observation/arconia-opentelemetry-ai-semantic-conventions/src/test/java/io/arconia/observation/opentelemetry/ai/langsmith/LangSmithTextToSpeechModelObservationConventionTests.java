package io.arconia.observation.opentelemetry.ai.langsmith;

import io.micrometer.common.KeyValue;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.junit.jupiter.api.Test;
import org.springframework.ai.audio.tts.DefaultTextToSpeechOptions;
import org.springframework.ai.audio.tts.TextToSpeechPrompt;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelObservationContext;
import org.springframework.ai.observation.conventions.AiProvider;

import io.arconia.observation.opentelemetry.ai.GenAiConventionFlavor;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link LangSmithTextToSpeechModelObservationConvention}.
 */
class LangSmithTextToSpeechModelObservationConventionTests {

    private final OpenTelemetryAiConventionsProperties properties = new OpenTelemetryAiConventionsProperties();

    private final LangSmithTextToSpeechModelObservationConvention convention =
            new LangSmithTextToSpeechModelObservationConvention(properties);

    @Test
    void shouldHaveLowCardinalityKeyValues() {
        assertThat(convention.getLowCardinalityKeyValues(createContext())).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "text_to_speech"),
                KeyValue.of(LangSmithAttributes.GEN_AI_SYSTEM, "openai"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey(), "gpt-4o-mini-tts"))
                .extracting(KeyValue::getKey)
                .doesNotContain(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey());
    }

    @Test
    void shouldHaveSpanKindAsHighCardinalityKeyValue() {
        assertThat(convention.getHighCardinalityKeyValues(createContext())).contains(
                KeyValue.of(LangSmithAttributes.LANGSMITH_SPAN_KIND, "llm"));
    }

    @Test
    void shouldCaptureTextByDefault() {
        properties.setFlavor(GenAiConventionFlavor.LANGSMITH);

        assertThat(convention.getHighCardinalityKeyValues(createContext())).extracting(KeyValue::getKey)
                .contains(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey());
    }

    private static TextToSpeechModelObservationContext createContext() {
        return TextToSpeechModelObservationContext.builder()
                .prompt(new TextToSpeechPrompt("Welcome to Arconia",
                        DefaultTextToSpeechOptions.builder().model("gpt-4o-mini-tts").build()))
                .provider(AiProvider.OPENAI.value())
                .build();
    }

}
