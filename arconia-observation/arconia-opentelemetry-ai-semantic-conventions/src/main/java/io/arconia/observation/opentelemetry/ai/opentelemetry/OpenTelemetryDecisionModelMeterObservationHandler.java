package io.arconia.observation.opentelemetry.ai.opentelemetry;

import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.decision.observation.DecisionModelMeterObservationHandler;
import org.springframework.ai.decision.observation.DecisionModelObservationContext;

import io.arconia.core.annotations.Internal;

/**
 * Records the token usage of decision model calls on the {@code gen_ai.client.token.usage} histogram, the same
 * way as for chat models, in place of the counters of Spring AI.
 */
@Internal
public final class OpenTelemetryDecisionModelMeterObservationHandler extends DecisionModelMeterObservationHandler {

    private final MeterRegistry meterRegistry;

    public OpenTelemetryDecisionModelMeterObservationHandler(MeterRegistry meterRegistry) {
        super(meterRegistry);
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void onStop(DecisionModelObservationContext context) {
        if (context.getResponse() != null) {
            Usage usage = context.getResponse().getMetadata().getUsage();
            OpenTelemetryTokenUsageMetricsGenerator.inputTokens(usage, context, meterRegistry);
            OpenTelemetryTokenUsageMetricsGenerator.outputTokens(usage, context, meterRegistry);
        }
    }

}
