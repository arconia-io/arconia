package io.arconia.observation.opentelemetry.ai.opentelemetry;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.springframework.ai.audio.tts.TextToSpeechMessage;
import org.springframework.ai.audio.tts.TextToSpeechOptions;
import org.springframework.ai.audio.tts.observation.DefaultTextToSpeechModelObservationConvention;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelObservationContext;
import org.springframework.ai.util.JsonHelper;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;
import io.arconia.observation.opentelemetry.ai.shared.GenAiContent;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;
import io.arconia.observation.opentelemetry.ai.shared.GenAiUsage;

/**
 * Convention for the calls to text-to-speech models, following the OpenTelemetry GenAI semantic conventions for
 * the attributes they define. The conventions have no operation for speech generation, so the operation keeps the
 * {@code text_to_speech} name of Spring AI, and the output type is {@code speech}. The voice, format, and speed
 * attributes of Spring AI are kept, since the conventions have none for them.
 * <p>
 * When message content is captured, the text read out is recorded as an input message on the span attributes.
 * The conventions define the content events for inference operations only, so it isn't recorded when the content
 * goes to span events or log events.
 */
@Incubating
public class OpenTelemetryTextToSpeechModelObservationConvention extends DefaultTextToSpeechModelObservationConvention {

    protected final JsonHelper jsonHelper = new JsonHelper();

    private final OpenTelemetryAiConventionsProperties properties;

    public OpenTelemetryTextToSpeechModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        this.properties = properties;
    }

    @Override
    public String getName() {
        return GenAiIncubatingMetrics.GEN_AI_CLIENT_OPERATION_DURATION_NAME;
    }

    @Override
    public String getContextualName(TextToSpeechModelObservationContext context) {
        TextToSpeechOptions options = context.getRequest().getOptions();
        String operationName = operationName(context);
        if (options != null && StringUtils.hasText(options.getModel())) {
            return "%s %s".formatted(operationName, options.getModel());
        }
        return operationName;
    }

    @Override
    public KeyValues getLowCardinalityKeyValues(TextToSpeechModelObservationContext context) {
        return GenAiConventionsConverter.withoutNoneValues(super.getLowCardinalityKeyValues(context));
    }

    // LOW CARDINALITY

    @Override
    protected KeyValue aiOperationType(TextToSpeechModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), operationName(context));
    }

    /**
     * Returns the operation name recorded in the span name and in {@code gen_ai.operation.name}.
     */
    protected String operationName(TextToSpeechModelObservationContext context) {
        return GenAiConventionsConverter.toOperationName(context.getOperationMetadata().operationType());
    }

    @Override
    protected KeyValue aiProvider(TextToSpeechModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(),
                GenAiConventionsConverter.toProviderName(context.getOperationMetadata().provider()));
    }

    // HIGH CARDINALITY

    @Override
    public KeyValues getHighCardinalityKeyValues(TextToSpeechModelObservationContext context) {
        var keyValues = super.getHighCardinalityKeyValues(context)
                .and(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(),
                        GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.SPEECH);
        keyValues = usageTokens(keyValues, context);
        if (properties.capturesMessageContent() && recordsContentOnSpanAttributes()) {
            keyValues = inputMessages(keyValues, context);
        }
        return keyValues;
    }

    /**
     * Records the token usage, which the Spring AI conventions don't record for text-to-speech calls.
     */
    protected KeyValues usageTokens(KeyValues keyValues, TextToSpeechModelObservationContext context) {
        return context.getResponse() != null
                ? GenAiUsage.tokenKeyValues(keyValues, context.getResponse().getMetadata().getUsage())
                : keyValues;
    }

    private boolean recordsContentOnSpanAttributes() {
        return properties.contentDestination() == OpenTelemetryAiConventionsProperties.InferenceContentDestination.SPAN_ATTRIBUTES;
    }

    // Content

    protected KeyValues inputMessages(KeyValues keyValues, TextToSpeechModelObservationContext context) {
        TextToSpeechMessage message = context.getRequest().getInstructions();
        if (message == null || !StringUtils.hasText(message.getText())) {
            return keyValues;
        }
        return keyValues.and(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey(),
                jsonHelper.toJson(GenAiContent.fromUserText(message.getText())));
    }

}
