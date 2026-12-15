package io.arconia.openfeature.gate;

/**
 * Thrown when a method guarded by a {@link FeatureGate} is called while its flag is off.
 */
public class FeatureNotAvailableException extends RuntimeException {

    private final String featureKey;

    public FeatureNotAvailableException(String featureKey) {
        super("The feature '%s' is not available".formatted(featureKey));
        this.featureKey = featureKey;
    }

    /**
     * Key of the flag that guards the feature.
     */
    public String getFeatureKey() {
        return featureKey;
    }

}
