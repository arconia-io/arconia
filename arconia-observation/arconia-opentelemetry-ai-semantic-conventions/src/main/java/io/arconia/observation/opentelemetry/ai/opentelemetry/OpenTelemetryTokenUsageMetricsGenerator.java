package io.arconia.observation.opentelemetry.ai.opentelemetry;

import java.util.ArrayList;
import java.util.List;

import io.micrometer.common.KeyValue;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tag;
import io.micrometer.observation.Observation;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.metadata.Usage;

import io.arconia.observation.ai.provider.AiProviderUsage;
import io.arconia.observation.opentelemetry.ai.shared.GenAiUsage;

final class OpenTelemetryTokenUsageMetricsGenerator {

    private OpenTelemetryTokenUsageMetricsGenerator() {}

    static void inputTokens(Usage usage, Observation.Context context, MeterRegistry meterRegistry) {
        record(GenAiIncubatingAttributes.GenAiTokenTypeIncubatingValues.INPUT, usage,
                usage.getPromptTokens(), context, meterRegistry);
    }

    /**
     * Records the output tokens including the reasoning tokens, as the conventions require, also for the providers
     * whose usage leaves them out.
     */
    static void outputTokens(Usage usage, Observation.Context context, MeterRegistry meterRegistry) {
        record(GenAiIncubatingAttributes.GenAiTokenTypeIncubatingValues.OUTPUT, usage,
                AiProviderUsage.outputTokens(usage), context, meterRegistry);
    }

    /**
     * Records the token count of the given type, skipping it when the provider didn't report the usage:
     * a sample of zero tokens would inflate the count of the histogram and skew its distribution.
     */
    private static void record(String tokenType, Usage usage, @Nullable Integer tokens,
            Observation.Context context, MeterRegistry meterRegistry) {
        if (GenAiUsage.isUnreported(usage) || tokens == null) {
            return;
        }
        DistributionSummary.builder(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME)
                .tag(GenAiIncubatingAttributes.GEN_AI_TOKEN_TYPE.getKey(), tokenType)
                .description(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_DESCRIPTION)
                .baseUnit(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_UNIT)
                .tags(createTags(context))
                .register(meterRegistry)
                .record(tokens);
    }

    private static List<Tag> createTags(Observation.Context context) {
        List<Tag> tags = new ArrayList<>();
        for (KeyValue keyValue : context.getLowCardinalityKeyValues()) {
            tags.add(Tag.of(keyValue.getKey(), keyValue.getValue()));
        }
        return tags;
    }

}
