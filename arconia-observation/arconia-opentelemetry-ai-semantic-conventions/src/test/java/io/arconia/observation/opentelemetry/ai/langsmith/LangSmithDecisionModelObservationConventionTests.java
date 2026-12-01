package io.arconia.observation.opentelemetry.ai.langsmith;

import io.micrometer.common.KeyValue;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.junit.jupiter.api.Test;
import org.springframework.ai.decision.DecisionOptions;
import org.springframework.ai.decision.DecisionPrompt;
import org.springframework.ai.decision.observation.DecisionModelObservationContext;
import org.springframework.ai.decision.question.YesNoQuestion;
import org.springframework.ai.observation.conventions.AiProvider;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link LangSmithDecisionModelObservationConvention}.
 */
class LangSmithDecisionModelObservationConventionTests {

    private final LangSmithDecisionModelObservationConvention convention = new LangSmithDecisionModelObservationConvention();

    @Test
    void shouldHaveLowCardinalityKeyValues() {
        assertThat(convention.getLowCardinalityKeyValues(createContext())).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "decision"),
                KeyValue.of(LangSmithAttributes.GEN_AI_SYSTEM, "openai"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey(), "gpt-5-mini"))
                .extracting(KeyValue::getKey)
                .doesNotContain(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey());
    }

    @Test
    void shouldHaveSpanKindAsHighCardinalityKeyValue() {
        assertThat(convention.getHighCardinalityKeyValues(createContext())).contains(
                KeyValue.of(LangSmithAttributes.LANGSMITH_SPAN_KIND, "llm"));
    }

    private static DecisionModelObservationContext createContext() {
        DecisionPrompt prompt = DecisionPrompt.builder()
                .text("Win a free cruise, click here!")
                .question("spam", YesNoQuestion.of("Is this message spam?"))
                .options(DecisionOptions.builder().model("gpt-5-mini").build())
                .build();
        return DecisionModelObservationContext.builder()
                .decisionPrompt(prompt)
                .provider(AiProvider.OPENAI.value())
                .build();
    }

}
