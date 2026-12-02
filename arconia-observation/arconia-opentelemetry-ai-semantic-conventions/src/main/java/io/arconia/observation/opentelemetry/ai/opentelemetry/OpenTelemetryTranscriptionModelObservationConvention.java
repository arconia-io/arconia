package io.arconia.observation.opentelemetry.ai.opentelemetry;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.springframework.ai.audio.transcription.AudioTranscriptionOptions;
import org.springframework.ai.audio.transcription.AudioTranscriptionResponse;
import org.springframework.ai.audio.transcription.observation.DefaultTranscriptionModelObservationConvention;
import org.springframework.ai.audio.transcription.observation.TranscriptionModelObservationContext;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.util.JsonHelper;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.ai.provider.AiProviderOptions;
import io.arconia.observation.ai.provider.AiProviderUsage;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;
import io.arconia.observation.opentelemetry.ai.shared.GenAiContent;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;
import io.arconia.observation.opentelemetry.ai.shared.GenAiUsage;

/**
 * Convention for the calls to transcription models, following the OpenTelemetry GenAI semantic conventions for
 * the attributes they define. The conventions have no operation for transcription, so the operation keeps the
 * {@code transcription} name of Spring AI, and the output type is {@code text}.
 * <p>
 * When message content is captured, the transcript is recorded as an output message on the span attributes. The
 * audio sent to the model isn't recorded. The conventions define the content events for inference operations only,
 * so the transcript isn't recorded when the content goes to span events or log events.
 */
@Incubating
public class OpenTelemetryTranscriptionModelObservationConvention extends DefaultTranscriptionModelObservationConvention {

    protected final JsonHelper jsonHelper = new JsonHelper();

    private final OpenTelemetryAiConventionsProperties properties;

    public OpenTelemetryTranscriptionModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        this.properties = properties;
    }

    @Override
    public String getName() {
        return GenAiIncubatingMetrics.GEN_AI_CLIENT_OPERATION_DURATION_NAME;
    }

    @Override
    public String getContextualName(TranscriptionModelObservationContext context) {
        AudioTranscriptionOptions options = context.getRequest().getOptions();
        String operationName = operationName(context);
        if (options != null && StringUtils.hasText(options.getModel())) {
            return "%s %s".formatted(operationName, options.getModel());
        }
        return operationName;
    }

    @Override
    public KeyValues getLowCardinalityKeyValues(TranscriptionModelObservationContext context) {
        return GenAiConventionsConverter.withoutNoneValues(super.getLowCardinalityKeyValues(context));
    }

    // LOW CARDINALITY

    @Override
    protected KeyValue aiOperationType(TranscriptionModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), operationName(context));
    }

    /**
     * Returns the operation name recorded in the span name and in {@code gen_ai.operation.name}.
     */
    protected String operationName(TranscriptionModelObservationContext context) {
        return GenAiConventionsConverter.toOperationName(context.getOperationMetadata().operationType());
    }

    @Override
    protected KeyValue aiProvider(TranscriptionModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(),
                GenAiConventionsConverter.toProviderName(context.getOperationMetadata().provider()));
    }

    // HIGH CARDINALITY

    @Override
    public KeyValues getHighCardinalityKeyValues(TranscriptionModelObservationContext context) {
        var keyValues = super.getHighCardinalityKeyValues(context)
                .and(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(),
                        GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.TEXT);
        keyValues = requestTemperature(keyValues, context);
        keyValues = usageTokens(keyValues, context);
        if (properties.capturesMessageContent() && recordsContentOnSpanAttributes()) {
            keyValues = outputMessages(keyValues, context);
        }
        return keyValues;
    }

    // Generic attributes read from the provider options

    private KeyValues requestTemperature(KeyValues keyValues, TranscriptionModelObservationContext context) {
        Double temperature = AiProviderOptions.temperature(context.getRequest().getOptions());
        if (temperature == null) {
            return keyValues;
        }
        return keyValues.and(GenAiIncubatingAttributes.GEN_AI_REQUEST_TEMPERATURE.getKey(), String.valueOf(temperature));
    }

    // Generic attributes read from the provider usage

    /**
     * Records the token usage, which some providers report only in their own response metadata.
     */
    protected KeyValues usageTokens(KeyValues keyValues, TranscriptionModelObservationContext context) {
        if (context.getResponse() == null) {
            return keyValues;
        }
        Usage usage = AiProviderUsage.transcriptionUsage(context.getResponse().getMetadata());
        if (GenAiUsage.isUnreported(usage)) {
            return keyValues;
        }
        if (usage.getPromptTokens() != null) {
            keyValues = keyValues.and(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey(),
                    String.valueOf(usage.getPromptTokens()));
        }
        if (usage.getCompletionTokens() != null) {
            keyValues = keyValues.and(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(),
                    String.valueOf(usage.getCompletionTokens()));
        }
        return keyValues;
    }

    private boolean recordsContentOnSpanAttributes() {
        return properties.contentDestination() == OpenTelemetryAiConventionsProperties.InferenceContentDestination.SPAN_ATTRIBUTES;
    }

    // Content

    protected KeyValues outputMessages(KeyValues keyValues, TranscriptionModelObservationContext context) {
        AudioTranscriptionResponse response = context.getResponse();
        if (response == null || response.getResult() == null || !StringUtils.hasText(response.getResult().getOutput())) {
            return keyValues;
        }
        return keyValues.and(GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey(),
                jsonHelper.toJson(GenAiContent.fromAssistantText(response.getResult().getOutput())));
    }

}
