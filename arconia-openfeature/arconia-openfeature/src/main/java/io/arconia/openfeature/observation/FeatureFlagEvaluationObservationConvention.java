package io.arconia.openfeature.observation;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationConvention;

import io.arconia.core.annotations.Incubating;

/**
 * {@link ObservationConvention} for the evaluation of a feature flag. Define a bean of this
 * type to change how evaluations are named and described.
 */
@Incubating
public interface FeatureFlagEvaluationObservationConvention extends ObservationConvention<FeatureFlagEvaluationObservationContext> {

    @Override
    default boolean supportsContext(Observation.Context context) {
        return context instanceof FeatureFlagEvaluationObservationContext;
    }

}
