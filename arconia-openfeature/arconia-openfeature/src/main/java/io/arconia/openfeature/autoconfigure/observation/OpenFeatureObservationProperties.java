package io.arconia.openfeature.autoconfigure.observation;

import org.springframework.boot.context.properties.ConfigurationProperties;

import io.arconia.core.annotations.Incubating;

/**
 * Configuration properties for the observation of feature flag evaluations.
 */
@ConfigurationProperties(prefix = OpenFeatureObservationProperties.CONFIG_PREFIX)
@Incubating
public class OpenFeatureObservationProperties {

    public static final String CONFIG_PREFIX = "arconia.openfeature.observations";

    /**
     * Whether each feature flag evaluation is observed.
     */
    private boolean enabled = true;

    /**
     * Identifier of the evaluation context in the observations.
     */
    private final ContextId contextId = new ContextId();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public ContextId getContextId() {
        return contextId;
    }

    public static class ContextId {

        /**
         * Whether the observations include the identifier of the evaluation context.
         * It is often the targeting key, which can identify a user.
         */
        private boolean enabled = false;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

    }

}
