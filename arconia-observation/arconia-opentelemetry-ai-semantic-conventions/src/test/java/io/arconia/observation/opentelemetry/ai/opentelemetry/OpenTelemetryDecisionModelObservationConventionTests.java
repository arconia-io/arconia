package io.arconia.observation.opentelemetry.ai.opentelemetry;

import com.openai.models.decisions.Decision;
import io.micrometer.common.KeyValue;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.decision.DecisionOptions;
import org.springframework.ai.decision.DecisionPrompt;
import org.springframework.ai.decision.DecisionResponse;
import org.springframework.ai.decision.DecisionResponseMetadata;
import org.springframework.ai.decision.answer.YesNoAnswer;
import org.springframework.ai.decision.observation.DecisionModelObservationContext;
import org.springframework.ai.decision.question.YesNoQuestion;
import org.springframework.ai.observation.conventions.AiProvider;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryDecisionModelObservationConvention}.
 */
class OpenTelemetryDecisionModelObservationConventionTests {

    private final OpenTelemetryDecisionModelObservationConvention convention =
            new OpenTelemetryDecisionModelObservationConvention();

    @Test
    void shouldHaveName() {
        assertThat(convention.getName()).isEqualTo(GenAiIncubatingMetrics.GEN_AI_CLIENT_OPERATION_DURATION_NAME);
    }

    @Test
    void contextualNameWhenModelIsDefined() {
        assertThat(convention.getContextualName(createContext("gpt-5-mini"))).isEqualTo("decision gpt-5-mini");
    }

    @Test
    void contextualNameWhenModelIsNotDefined() {
        assertThat(convention.getContextualName(createContext(null))).isEqualTo("decision");
    }

    @Test
    void shouldHaveLowCardinalityKeyValues() {
        DecisionModelObservationContext context = createContext("gpt-5-mini");
        context.setResponse(createResponse(context, new DefaultUsage(50, 1, 51)));

        assertThat(convention.getLowCardinalityKeyValues(context)).containsExactlyInAnyOrder(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "decision"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "openai"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey(), "gpt-5-mini"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_RESPONSE_MODEL.getKey(), "gpt-5-mini-2026-01-01"));
    }

    @Test
    void shouldOmitModelsWhenNotAvailable() {
        DecisionModelObservationContext context = createContext(null);

        assertThat(convention.getLowCardinalityKeyValues(context))
                .noneMatch(keyValue -> KeyValue.NONE_VALUE.equals(keyValue.getValue()))
                .extracting(KeyValue::getKey)
                .doesNotContain(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey(),
                        GenAiIncubatingAttributes.GEN_AI_RESPONSE_MODEL.getKey());
    }

    @Test
    void shouldHaveHighCardinalityKeyValues() {
        DecisionModelObservationContext context = createContext("gpt-5-mini");
        context.setResponse(createResponse(context, new DefaultUsage(50, 1, 51)));

        assertThat(convention.getHighCardinalityKeyValues(context)).containsExactlyInAnyOrder(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_RESPONSE_ID.getKey(), "resp-1"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey(), "50"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(), "1"),
                KeyValue.of("gen_ai.usage.total_tokens", "51"));
    }

    @Test
    void shouldHaveReasoningTokensFromProviderUsage() {
        Decision.Usage nativeUsage = Decision.Usage.builder()
                .inputTokens(50)
                .inputTokensDetails(Decision.Usage.InputTokensDetails.builder().cachedTokens(0).cacheWriteTokens(0).build())
                .outputTokens(4)
                .outputTokensDetails(Decision.Usage.OutputTokensDetails.builder().reasoningTokens(3).build())
                .totalTokens(54)
                .build();
        DecisionModelObservationContext context = createContext("gpt-5-mini");
        context.setResponse(createResponse(context, new DefaultUsage(50, 4, 54, nativeUsage)));

        assertThat(convention.getHighCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_REASONING_OUTPUT_TOKENS.getKey(), "3"));
    }

    @Test
    void shouldOmitTokenUsageWhenNotReported() {
        DecisionModelObservationContext context = createContext("gpt-5-mini");
        context.setResponse(createResponse(context, new EmptyUsage()));

        assertThat(convention.getHighCardinalityKeyValues(context)).extracting(KeyValue::getKey)
                .containsExactly(GenAiIncubatingAttributes.GEN_AI_RESPONSE_ID.getKey());
    }

    // Helpers

    static DecisionModelObservationContext createContext(@Nullable String model) {
        DecisionPrompt prompt = DecisionPrompt.builder()
                .text("Win a free cruise, click here!")
                .question("spam", YesNoQuestion.of("Is this message spam?"))
                .options(DecisionOptions.builder().model(model).build())
                .build();
        return DecisionModelObservationContext.builder()
                .decisionPrompt(prompt)
                .provider(AiProvider.OPENAI.value())
                .build();
    }

    static DecisionResponse createResponse(DecisionModelObservationContext context, Usage usage) {
        return DecisionResponse.builder(context.getRequest())
                .answer("spam", YesNoAnswer.builder().probability(0.97).build())
                .metadata(DecisionResponseMetadata.builder()
                        .id("resp-1")
                        .model("gpt-5-mini-2026-01-01")
                        .usage(usage)
                        .build())
                .build();
    }

}
