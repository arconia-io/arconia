package io.arconia.observation.opentelemetry.ai.opentelemetry;

import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.ai.audio.tts.observation.TextToSpeechModelMeterObservationHandler;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelObservationContext;
import org.springframework.ai.chat.metadata.Usage;

import io.arconia.core.annotations.Internal;

/**
 * Records the token usage of text-to-speech model calls on the {@code gen_ai.client.token.usage} histogram, the same
 * way as for chat models, in place of the counters of Spring AI.
 */
@Internal
public final class OpenTelemetryTextToSpeechModelMeterObservationHandler extends TextToSpeechModelMeterObservationHandler {

    private final MeterRegistry meterRegistry;

    public OpenTelemetryTextToSpeechModelMeterObservationHandler(MeterRegistry meterRegistry) {
        super(meterRegistry);
        this.meterRegistry = meterRegistry;
    }

    @Override
    public void onStop(TextToSpeechModelObservationContext context) {
        if (context.getResponse() != null) {
            Usage usage = context.getResponse().getMetadata().getUsage();
            OpenTelemetryTokenUsageMetricsGenerator.inputTokens(usage, context, meterRegistry);
            OpenTelemetryTokenUsageMetricsGenerator.outputTokens(usage, context, meterRegistry);
        }
    }

}
