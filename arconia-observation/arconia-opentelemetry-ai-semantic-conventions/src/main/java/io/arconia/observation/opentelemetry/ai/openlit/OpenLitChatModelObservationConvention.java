package io.arconia.observation.opentelemetry.ai.openlit;

import java.util.Objects;
import java.util.stream.Collectors;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.springframework.ai.chat.observation.ChatModelObservationContext;

import io.arconia.observation.opentelemetry.ai.GenAiContentDestination;
import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryChatModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.shared.GenAiContent;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;

/**
 * OpenLIT flavor of {@link OpenTelemetryChatModelObservationConvention}.
 *
 * @see <a href="https://github.com/openlit/openlit">OpenLIT</a>
 */
@Incubating
public final class OpenLitChatModelObservationConvention extends OpenTelemetryChatModelObservationConvention {

    public OpenLitChatModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        super(properties);
    }

    @Override
    protected KeyValue aiProvider(ChatModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(),
                GenAiConventionsConverter.toOpenLitProviderName(context.getOperationMetadata().provider()));
    }

    /**
     * Records the reasoning of the model also as {@code gen_ai.content.reasoning}, the only place the OpenLIT UI
     * shows it from, when message content is captured.
     */
    @Override
    public KeyValues getHighCardinalityKeyValues(ChatModelObservationContext context) {
        KeyValues keyValues = super.getHighCardinalityKeyValues(context);
        if (!getProperties().capturesContentIn(GenAiContentDestination.SPAN_ATTRIBUTES) || context.getResponse() == null) {
            return keyValues;
        }
        String reasoning = context.getResponse().getResults().stream()
                .flatMap(generation -> generation.getOutput().getReasoning().stream())
                .map(GenAiContent::reasoningText)
                .filter(Objects::nonNull)
                .collect(Collectors.joining("\n\n"));
        return reasoning.isEmpty() ? keyValues : keyValues.and(OpenLitAttributes.GEN_AI_CONTENT_REASONING, reasoning);
    }

    @Override
    protected KeyValues requestStream(KeyValues keyValues, ChatModelObservationContext context) {
        if (context.isStreaming()) {
            return keyValues.and(OpenLitAttributes.GEN_AI_REQUEST_IS_STREAM, String.valueOf(true));
        }
        return keyValues;
    }

}
