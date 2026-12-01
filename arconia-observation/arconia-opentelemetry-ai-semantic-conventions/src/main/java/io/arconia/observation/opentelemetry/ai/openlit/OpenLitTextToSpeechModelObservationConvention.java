package io.arconia.observation.opentelemetry.ai.openlit;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.springframework.ai.audio.tts.TextToSpeechOptions;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelObservationContext;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryTextToSpeechModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;

/**
 * OpenLIT flavor of {@link OpenTelemetryTextToSpeechModelObservationConvention}. As the OpenLIT SDK does, the
 * operation is named {@code audio}, and the voice, format, and speed are recorded under the attribute keys the
 * OpenLIT UI reads.
 *
 * @see <a href="https://github.com/openlit/openlit">OpenLIT</a>
 */
@Incubating
public final class OpenLitTextToSpeechModelObservationConvention extends OpenTelemetryTextToSpeechModelObservationConvention {

    public OpenLitTextToSpeechModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        super(properties);
    }

    @Override
    protected String operationName(TextToSpeechModelObservationContext context) {
        return GenAiConventionsConverter.toOpenLitOperationName(context.getOperationMetadata().operationType());
    }

    @Override
    protected KeyValue aiProvider(TextToSpeechModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(),
                GenAiConventionsConverter.toOpenLitProviderName(context.getOperationMetadata().provider()));
    }

    @Override
    protected KeyValues requestAudioVoice(KeyValues keyValues, TextToSpeechModelObservationContext context) {
        TextToSpeechOptions options = context.getRequest().getOptions();
        if (options != null && StringUtils.hasText(options.getVoice())) {
            return keyValues.and(OpenLitAttributes.GEN_AI_REQUEST_AUDIO_VOICE, options.getVoice());
        }
        return keyValues;
    }

    @Override
    protected KeyValues requestAudioResponseFormat(KeyValues keyValues, TextToSpeechModelObservationContext context) {
        TextToSpeechOptions options = context.getRequest().getOptions();
        if (options != null && StringUtils.hasText(options.getFormat())) {
            return keyValues.and(OpenLitAttributes.GEN_AI_REQUEST_AUDIO_RESPONSE_FORMAT, options.getFormat());
        }
        return keyValues;
    }

    @Override
    protected KeyValues requestAudioSpeed(KeyValues keyValues, TextToSpeechModelObservationContext context) {
        TextToSpeechOptions options = context.getRequest().getOptions();
        if (options != null && options.getSpeed() != null) {
            return keyValues.and(OpenLitAttributes.GEN_AI_REQUEST_AUDIO_SPEED, String.valueOf(options.getSpeed()));
        }
        return keyValues;
    }

    @Override
    protected KeyValues requestStream(KeyValues keyValues, TextToSpeechModelObservationContext context) {
        if (context.isStreaming()) {
            return keyValues.and(OpenLitAttributes.GEN_AI_REQUEST_IS_STREAM, String.valueOf(true));
        }
        return keyValues;
    }

}
