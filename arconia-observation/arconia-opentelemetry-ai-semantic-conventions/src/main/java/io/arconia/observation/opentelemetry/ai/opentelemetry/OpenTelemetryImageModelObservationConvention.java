package io.arconia.observation.opentelemetry.ai.opentelemetry;

import java.util.List;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.springframework.ai.image.ImageMessage;
import org.springframework.ai.image.ImageOptions;
import org.springframework.ai.image.observation.DefaultImageModelObservationConvention;
import org.springframework.ai.image.observation.ImageModelObservationContext;
import org.springframework.ai.util.JsonHelper;
import org.springframework.util.CollectionUtils;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;
import io.arconia.observation.opentelemetry.ai.shared.GenAiContent;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;
import io.arconia.observation.opentelemetry.ai.shared.GenAiUsage;

@Incubating
public class OpenTelemetryImageModelObservationConvention extends DefaultImageModelObservationConvention {

    protected final JsonHelper jsonHelper = new JsonHelper();

    private final OpenTelemetryAiConventionsProperties properties;

    public OpenTelemetryImageModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        this.properties = properties;
    }

    @Override
    public String getName() {
        return GenAiIncubatingMetrics.GEN_AI_CLIENT_OPERATION_DURATION_NAME;
    }

    @Override
    public KeyValues getLowCardinalityKeyValues(ImageModelObservationContext context) {
        return GenAiConventionsConverter.withoutNoneValues(super.getLowCardinalityKeyValues(context));
    }

    @Override
    protected KeyValue aiOperationType(ImageModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(),
                GenAiConventionsConverter.toOperationName(context.getOperationMetadata().operationType()));
    }

    @Override
    protected KeyValue aiProvider(ImageModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(),
                GenAiConventionsConverter.toProviderName(context.getOperationMetadata().provider()));
    }

    @Override
    public KeyValues getHighCardinalityKeyValues(ImageModelObservationContext context) {
        var keyValues = super.getHighCardinalityKeyValues(context);
        keyValues = outputType(keyValues, context);
        keyValues = requestChoiceCount(keyValues, context);
        keyValues = usageTokens(keyValues, context);
        if (properties.capturesMessageContent() && recordsContentOnSpanAttributes()) {
            keyValues = inputMessages(keyValues, context);
        }
        return keyValues;
    }

    protected KeyValues outputType(KeyValues keyValues, ImageModelObservationContext context) {
        return keyValues.and(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(),
                GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.IMAGE);
    }

    /**
     * Records the number of images to generate only when it isn't 1, as the conventions require.
     */
    private KeyValues requestChoiceCount(KeyValues keyValues, ImageModelObservationContext context) {
        ImageOptions options = context.getRequest().getOptions();
        if (options == null || options.getN() == null || options.getN() == 1) {
            return keyValues;
        }
        return keyValues.and(GenAiIncubatingAttributes.GEN_AI_REQUEST_CHOICE_COUNT.getKey(), String.valueOf(options.getN()));
    }

    /**
     * Records the token usage, which the Spring AI conventions don't record for image calls.
     */
    protected KeyValues usageTokens(KeyValues keyValues, ImageModelObservationContext context) {
        return context.getResponse() != null
                ? GenAiUsage.tokenKeyValues(keyValues, context.getResponse().getMetadata().getUsage())
                : keyValues;
    }

    private boolean recordsContentOnSpanAttributes() {
        return properties.contentDestination() == OpenTelemetryAiConventionsProperties.InferenceContentDestination.SPAN_ATTRIBUTES;
    }

    // Content

    /**
     * Records the prompt of the image as input messages. The generated images aren't recorded.
     */
    protected KeyValues inputMessages(KeyValues keyValues, ImageModelObservationContext context) {
        List<ImageMessage> messages = context.getRequest().getInstructions();
        if (CollectionUtils.isEmpty(messages)) {
            return keyValues;
        }
        var inputMessages = GenAiContent.fromImageMessages(messages);
        if (inputMessages.isEmpty()) {
            return keyValues;
        }
        return keyValues.and(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey(), jsonHelper.toJson(inputMessages));
    }

}
