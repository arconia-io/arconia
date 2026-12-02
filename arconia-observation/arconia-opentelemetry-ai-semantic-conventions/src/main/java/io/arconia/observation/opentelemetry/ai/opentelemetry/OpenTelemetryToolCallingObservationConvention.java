package io.arconia.observation.opentelemetry.ai.opentelemetry;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.springframework.ai.tool.observation.DefaultToolCallingObservationConvention;
import org.springframework.ai.tool.observation.ToolCallingObservationContext;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;

import io.arconia.observation.opentelemetry.ai.GenAiContentDestination;
import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;

@Incubating
public class OpenTelemetryToolCallingObservationConvention extends DefaultToolCallingObservationConvention {

    private final OpenTelemetryAiConventionsProperties properties;

    public OpenTelemetryToolCallingObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        this.properties = properties;
    }

    @Override
    public String getContextualName(ToolCallingObservationContext context) {
        Assert.notNull(context, "context cannot be null");
        String operationName = GenAiConventionsConverter.toOperationName(context.getOperationMetadata().operationType());
        String toolName = context.getToolDefinition().name();
        return "%s %s".formatted(operationName, toolName);
    }

    // LOW CARDINALITY

    @Override
    protected KeyValue aiOperationType(ToolCallingObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(),
                GenAiConventionsConverter.toOperationName(context.getOperationMetadata().operationType()));
    }

    @Override
    protected KeyValue aiProvider(ToolCallingObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(),
                GenAiConventionsConverter.toProviderName(context.getOperationMetadata().provider()));
    }

    @Override
    protected KeyValue toolDefinitionName(ToolCallingObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_TOOL_NAME.getKey(), context.getToolDefinition().name());
    }

    @Override
    protected KeyValue toolType(ToolCallingObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_TOOL_TYPE.getKey(), context.getToolType());
    }

    // HIGH CARDINALITY

    @Override
    public KeyValues getHighCardinalityKeyValues(ToolCallingObservationContext context) {
        var keyValues = KeyValues.empty();
        keyValues = toolDefinitionDescription(keyValues, context);
        keyValues = toolCallId(keyValues, context);
        // The input schema of the tool, which Spring AI records as spring.ai.tool.definition.schema, is left out:
        // the conventions record it with the tool definitions of the model call already.
        if (properties.capturesContentIn(GenAiContentDestination.SPAN_ATTRIBUTES)) {
            keyValues = toolCallArguments(keyValues, context);
            keyValues = toolCallResult(keyValues, context);
        }
        return keyValues;
    }

    @Override
    protected KeyValues toolDefinitionDescription(KeyValues keyValues, ToolCallingObservationContext context) {
        String toolDescription = context.getToolDefinition().description();
        return keyValues.and(
                GenAiIncubatingAttributes.GEN_AI_TOOL_DESCRIPTION.getKey(),
                toolDescription);
    }

    @Override
    protected KeyValues toolCallId(KeyValues keyValues, ToolCallingObservationContext context) {
        String toolCallId = context.getToolCallId();
        if (!StringUtils.hasText(toolCallId)) {
            return keyValues;
        }
        return keyValues.and(
                GenAiIncubatingAttributes.GEN_AI_TOOL_CALL_ID.getKey(),
                toolCallId);
    }

    protected KeyValues toolCallArguments(KeyValues keyValues, ToolCallingObservationContext context) {
        String toolCallArguments = context.getToolCallArguments();
        return keyValues.and(
                GenAiAttributes.GEN_AI_TOOL_CALL_ARGUMENTS,
                toolCallArguments);
    }

    protected KeyValues toolCallResult(KeyValues keyValues, ToolCallingObservationContext context) {
        String toolCallResult = context.getToolCallResult();
        if (toolCallResult != null) {
            return keyValues.and(
                    GenAiAttributes.GEN_AI_TOOL_CALL_RESULT,
                    toolCallResult);
        }
        return keyValues;
    }

}
