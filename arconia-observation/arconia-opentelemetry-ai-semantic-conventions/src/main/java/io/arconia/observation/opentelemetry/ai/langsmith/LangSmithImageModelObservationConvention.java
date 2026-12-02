package io.arconia.observation.opentelemetry.ai.langsmith;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;

import org.springframework.ai.image.observation.ImageModelObservationContext;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryImageModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;

/**
 * LangSmith flavor of {@link OpenTelemetryImageModelObservationConvention}.
 *
 * @see <a href="https://docs.langchain.com/langsmith/trace-with-opentelemetry">LangSmith</a>
 */
@Incubating
public final class LangSmithImageModelObservationConvention extends OpenTelemetryImageModelObservationConvention {

    public LangSmithImageModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        super(properties);
    }

    // LOW CARDINALITY

    @Override
    protected KeyValue aiProvider(ImageModelObservationContext context) {
        return KeyValue.of(LangSmithAttributes.GEN_AI_SYSTEM,
                GenAiConventionsConverter.toLangSmithProviderName(context.getOperationMetadata().provider()));
    }

    // HIGH CARDINALITY

    @Override
    public KeyValues getHighCardinalityKeyValues(ImageModelObservationContext context) {
        return super.getHighCardinalityKeyValues(context).and(langSmithSpanKind(context));
    }

    @Override
    protected KeyValues usageTokens(KeyValues keyValues, ImageModelObservationContext context) {
        // LangSmith requires integer token counts, but Micrometer only supports Strings.
        // Therefore, the token usage is captured via OpenTelemetry APIs directly.
        return keyValues;
    }

    private KeyValue langSmithSpanKind(ImageModelObservationContext context) {
        return KeyValue.of(LangSmithAttributes.LANGSMITH_SPAN_KIND,
                GenAiConventionsConverter.toLangSmithSpanKind(context.getOperationMetadata().operationType()));
    }

}
