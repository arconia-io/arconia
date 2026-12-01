package io.arconia.observation.opentelemetry.ai.opentelemetry;

import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.image.observation.ImageModelMeterObservationHandler;
import org.springframework.ai.image.observation.ImageModelObservationContext;

import io.arconia.core.annotations.Internal;

/**
 * Records the token usage of image model calls on the {@code gen_ai.client.token.usage} histogram, the same
 * way as for chat models, in place of the counters of Spring AI.
 */
@Internal
public final class OpenTelemetryImageModelMeterObservationHandler extends ImageModelMeterObservationHandler {

    private final MeterRegistry meterRegistry;

    public OpenTelemetryImageModelMeterObservationHandler(MeterRegistry meterRegistry) {
        super(meterRegistry);
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void onStop(ImageModelObservationContext context) {
        if (context.getResponse() != null) {
            Usage usage = context.getResponse().getMetadata().getUsage();
            OpenTelemetryTokenUsageMetricsGenerator.inputTokens(usage, context, meterRegistry);
            OpenTelemetryTokenUsageMetricsGenerator.outputTokens(usage, context, meterRegistry);
        }
    }

}
