package io.arconia.observation.opentelemetry.ai.openlit;

import io.micrometer.common.KeyValue;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.junit.jupiter.api.Test;
import org.springframework.ai.decision.DecisionPrompt;
import org.springframework.ai.decision.observation.DecisionModelObservationContext;
import org.springframework.ai.decision.question.YesNoQuestion;
import org.springframework.ai.observation.conventions.AiProvider;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenLitDecisionModelObservationConvention}.
 */
class OpenLitDecisionModelObservationConventionTests {

    private final OpenLitDecisionModelObservationConvention convention = new OpenLitDecisionModelObservationConvention();

    @Test
    void shouldReportProviderWithTheNameOpenLitRecognizes() {
        assertThat(convention.getLowCardinalityKeyValues(context(AiProvider.GOOGLE_GENAI_AI)))
                .contains(KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "gcp.gemini"));
    }

    @Test
    void shouldReportOtherProvidersAsTheBaseConvention() {
        assertThat(convention.getLowCardinalityKeyValues(context(AiProvider.OPENAI)))
                .contains(KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "openai"));
    }

    private static DecisionModelObservationContext context(AiProvider provider) {
        return DecisionModelObservationContext.builder()
                .decisionPrompt(DecisionPrompt.builder()
                        .text("Win a free cruise, click here!")
                        .question("spam", YesNoQuestion.of("Is this message spam?"))
                        .build())
                .provider(provider.value())
                .build();
    }

}
