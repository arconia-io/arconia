package io.arconia.observation.opentelemetry.ai.opentelemetry;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.decision.DecisionOptions;
import org.springframework.ai.decision.observation.DecisionModelObservationContext;
import org.springframework.ai.decision.observation.DefaultDecisionModelObservationConvention;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.ai.provider.AiProviderUsage;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;
import io.arconia.observation.opentelemetry.ai.shared.GenAiUsage;

/**
 * Convention for the calls to decision models, following the OpenTelemetry GenAI semantic conventions for the
 * attributes they define. The conventions have no operation for decision models, so the operation keeps the
 * {@code decision} name of Spring AI, like image generation keeps {@code image}. The questions and answers aren't
 * captured: they don't fit the message format of the conventions.
 */
@Incubating
public class OpenTelemetryDecisionModelObservationConvention extends DefaultDecisionModelObservationConvention {

    @Override
    public String getName() {
        return GenAiIncubatingMetrics.GEN_AI_CLIENT_OPERATION_DURATION_NAME;
    }

    @Override
    public String getContextualName(DecisionModelObservationContext context) {
        DecisionOptions options = context.getRequest().getOptions();
        String operationName = GenAiConventionsConverter.toOperationName(context.getOperationMetadata().operationType());
        if (options != null && StringUtils.hasText(options.getModel())) {
            return "%s %s".formatted(operationName, options.getModel());
        }
        return operationName;
    }

    @Override
    public KeyValues getLowCardinalityKeyValues(DecisionModelObservationContext context) {
        return GenAiConventionsConverter.withoutNoneValues(super.getLowCardinalityKeyValues(context));
    }

    // LOW CARDINALITY

    @Override
    protected KeyValue aiOperationType(DecisionModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(),
                GenAiConventionsConverter.toOperationName(context.getOperationMetadata().operationType()));
    }

    @Override
    protected KeyValue aiProvider(DecisionModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(),
                GenAiConventionsConverter.toProviderName(context.getOperationMetadata().provider()));
    }

    // HIGH CARDINALITY

    @Override
    public KeyValues getHighCardinalityKeyValues(DecisionModelObservationContext context) {
        var keyValues = super.getHighCardinalityKeyValues(context);
        keyValues = usageReasoningOutputTokens(keyValues, context);
        return keyValues;
    }

    @Override
    protected KeyValues usageInputTokens(KeyValues keyValues, DecisionModelObservationContext context) {
        return isUsageReported(context) ? super.usageInputTokens(keyValues, context) : keyValues;
    }

    /**
     * Records the output tokens including the reasoning tokens, as the conventions require, also for the providers
     * whose usage leaves them out.
     */
    @Override
    protected KeyValues usageOutputTokens(KeyValues keyValues, DecisionModelObservationContext context) {
        Integer outputTokens = isUsageReported(context) ? AiProviderUsage.outputTokens(usage(context)) : null;
        if (outputTokens == null) {
            return keyValues;
        }
        return keyValues.and(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(), String.valueOf(outputTokens));
    }

    @Override
    protected KeyValues usageTotalTokens(KeyValues keyValues, DecisionModelObservationContext context) {
        return isUsageReported(context) ? super.usageTotalTokens(keyValues, context) : keyValues;
    }

    /**
     * Whether the provider reported the token usage. Otherwise, Spring AI records the zeros of the usage it falls
     * back to as if they were actual counts.
     */
    private static boolean isUsageReported(DecisionModelObservationContext context) {
        return !GenAiUsage.isUnreported(usage(context));
    }

    private static @Nullable Usage usage(DecisionModelObservationContext context) {
        return context.getResponse() != null ? context.getResponse().getMetadata().getUsage() : null;
    }

    // Generic attributes read from the provider usage

    protected KeyValues usageReasoningOutputTokens(KeyValues keyValues, DecisionModelObservationContext context) {
        Long reasoningTokens = AiProviderUsage.reasoningOutputTokens(usage(context));
        if (reasoningTokens == null) {
            return keyValues;
        }
        return keyValues.and(GenAiIncubatingAttributes.GEN_AI_USAGE_REASONING_OUTPUT_TOKENS.getKey(),
                String.valueOf(reasoningTokens));
    }

}
