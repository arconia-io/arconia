package io.arconia.observation.opentelemetry.ai.openlit;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.springframework.ai.audio.transcription.observation.TranscriptionModelObservationContext;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryTranscriptionModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;

/**
 * OpenLIT flavor of {@link OpenTelemetryTranscriptionModelObservationConvention}. As the OpenLIT SDK does, the
 * operation is named {@code speech_to_text}.
 *
 * @see <a href="https://github.com/openlit/openlit">OpenLIT</a>
 */
@Incubating
public final class OpenLitTranscriptionModelObservationConvention extends OpenTelemetryTranscriptionModelObservationConvention {

    public OpenLitTranscriptionModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        super(properties);
    }

    @Override
    protected String operationName(TranscriptionModelObservationContext context) {
        return GenAiConventionsConverter.toOpenLitOperationName(context.getOperationMetadata().operationType());
    }

    @Override
    protected KeyValue aiProvider(TranscriptionModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(),
                GenAiConventionsConverter.toOpenLitProviderName(context.getOperationMetadata().provider()));
    }

    @Override
    protected KeyValues requestStream(KeyValues keyValues, TranscriptionModelObservationContext context) {
        if (context.isStreaming()) {
            return keyValues.and(OpenLitAttributes.GEN_AI_REQUEST_IS_STREAM, String.valueOf(true));
        }
        return keyValues;
    }

}
