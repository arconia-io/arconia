package io.arconia.observation.opentelemetry.ai.openlit;

import io.micrometer.common.KeyValue;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.springframework.ai.decision.observation.DecisionModelObservationContext;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryDecisionModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;

/**
 * OpenLIT flavor of {@link OpenTelemetryDecisionModelObservationConvention}, reporting the provider with the names
 * OpenLIT recognizes, like the conventions of the other model types of this flavor.
 *
 * @see <a href="https://github.com/openlit/openlit">OpenLIT</a>
 */
@Incubating
public final class OpenLitDecisionModelObservationConvention extends OpenTelemetryDecisionModelObservationConvention {

    @Override
    protected KeyValue aiProvider(DecisionModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(),
                GenAiConventionsConverter.toOpenLitProviderName(context.getOperationMetadata().provider()));
    }

}
