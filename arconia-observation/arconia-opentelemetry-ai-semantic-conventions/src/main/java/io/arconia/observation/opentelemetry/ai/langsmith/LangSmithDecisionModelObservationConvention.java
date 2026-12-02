package io.arconia.observation.opentelemetry.ai.langsmith;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;

import org.springframework.ai.decision.observation.DecisionModelObservationContext;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryDecisionModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;

/**
 * LangSmith flavor of {@link OpenTelemetryDecisionModelObservationConvention}.
 *
 * @see <a href="https://docs.langchain.com/langsmith/trace-with-opentelemetry">LangSmith</a>
 */
@Incubating
public final class LangSmithDecisionModelObservationConvention extends OpenTelemetryDecisionModelObservationConvention {

    // LOW CARDINALITY

    @Override
    protected KeyValue aiProvider(DecisionModelObservationContext context) {
        return KeyValue.of(LangSmithAttributes.GEN_AI_SYSTEM,
                GenAiConventionsConverter.toLangSmithProviderName(context.getOperationMetadata().provider()));
    }

    // HIGH CARDINALITY

    @Override
    public KeyValues getHighCardinalityKeyValues(DecisionModelObservationContext context) {
        return super.getHighCardinalityKeyValues(context).and(langSmithSpanKind(context));
    }

    @Override
    protected KeyValues usageInputTokens(KeyValues keyValues, DecisionModelObservationContext context) {
        // LangSmith requires integer token counts, but Micrometer only supports Strings.
        // Therefore, the token usage is captured via OpenTelemetry APIs directly.
        return keyValues;
    }

    @Override
    protected KeyValues usageOutputTokens(KeyValues keyValues, DecisionModelObservationContext context) {
        // LangSmith requires integer token counts, but Micrometer only supports Strings.
        // Therefore, the token usage is captured via OpenTelemetry APIs directly.
        return keyValues;
    }

    @Override
    protected KeyValues usageTotalTokens(KeyValues keyValues, DecisionModelObservationContext context) {
        // LangSmith requires integer token counts, but Micrometer only supports Strings.
        // Therefore, the token usage is captured via OpenTelemetry APIs directly.
        return keyValues;
    }

    @Override
    protected KeyValues usageReasoningOutputTokens(KeyValues keyValues, DecisionModelObservationContext context) {
        // LangSmith requires integer reasoning tokens, but Micrometer only supports Strings.
        // Therefore, the token usage is captured via OpenTelemetry APIs directly.
        return keyValues;
    }

    private KeyValue langSmithSpanKind(DecisionModelObservationContext context) {
        return KeyValue.of(LangSmithAttributes.LANGSMITH_SPAN_KIND,
                GenAiConventionsConverter.toLangSmithSpanKind(context.getOperationMetadata().operationType()));
    }

}
