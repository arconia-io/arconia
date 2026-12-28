package io.arconia.openfeature.observation;

import dev.openfeature.sdk.FlagEvaluationDetails;

import io.micrometer.observation.Observation;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * Context of the observation of a feature flag evaluation. The result of the evaluation
 * is available once the evaluation has completed.
 */
@Incubating
public class FeatureFlagEvaluationObservationContext extends Observation.Context {

    private final String flagKey;

    @Nullable
    private final String providerName;

    @Nullable
    private FlagEvaluationDetails<?> details;

    @Nullable
    private String targetingKey;

    public FeatureFlagEvaluationObservationContext(String flagKey, @Nullable String providerName) {
        Assert.hasText(flagKey, "flagKey cannot be null or empty");
        this.flagKey = flagKey;
        this.providerName = providerName;
    }

    /**
     * Key of the flag being evaluated.
     */
    public String getFlagKey() {
        return flagKey;
    }

    /**
     * Name of the provider that evaluates the flag, when it has one.
     */
    @Nullable
    public String getProviderName() {
        return providerName;
    }

    /**
     * Result of the evaluation, once it has completed.
     */
    @Nullable
    public FlagEvaluationDetails<?> getDetails() {
        return details;
    }

    public void setDetails(@Nullable FlagEvaluationDetails<?> details) {
        this.details = details;
    }

    /**
     * Targeting key of the evaluation context, when it has one. It often identifies a user.
     */
    @Nullable
    public String getTargetingKey() {
        return targetingKey;
    }

    public void setTargetingKey(@Nullable String targetingKey) {
        this.targetingKey = targetingKey;
    }

}
