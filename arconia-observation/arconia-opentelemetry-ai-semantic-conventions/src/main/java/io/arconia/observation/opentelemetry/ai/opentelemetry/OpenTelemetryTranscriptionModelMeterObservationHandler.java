package io.arconia.observation.opentelemetry.ai.opentelemetry;

import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.ai.audio.transcription.observation.TranscriptionModelMeterObservationHandler;
import org.springframework.ai.audio.transcription.observation.TranscriptionModelObservationContext;
import org.springframework.ai.chat.metadata.Usage;

import io.arconia.core.annotations.Internal;
import io.arconia.observation.ai.provider.AiProviderUsage;

/**
 * Records the token usage of transcription model calls on the {@code gen_ai.client.token.usage} histogram, the same
 * way as for chat models, in place of the counters of Spring AI.
 */
@Internal
public final class OpenTelemetryTranscriptionModelMeterObservationHandler extends TranscriptionModelMeterObservationHandler {

    private final MeterRegistry meterRegistry;

    public OpenTelemetryTranscriptionModelMeterObservationHandler(MeterRegistry meterRegistry) {
        super(meterRegistry);
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void onStop(TranscriptionModelObservationContext context) {
        if (context.getResponse() != null) {
            Usage usage = AiProviderUsage.transcriptionUsage(context.getResponse().getMetadata());
            OpenTelemetryTokenUsageMetricsGenerator.inputTokens(usage, context, meterRegistry);
            OpenTelemetryTokenUsageMetricsGenerator.outputTokens(usage, context, meterRegistry);
        }
    }

}
