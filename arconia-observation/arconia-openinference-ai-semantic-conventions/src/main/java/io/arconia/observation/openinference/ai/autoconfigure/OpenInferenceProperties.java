package io.arconia.observation.openinference.ai.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.openinference.ai.OpenInferenceOptions;

/**
 * Configuration properties for the OpenInference instrumentation.
 */
@Incubating
@ConfigurationProperties(prefix = OpenInferenceProperties.CONFIG_PREFIX)
public class OpenInferenceProperties extends OpenInferenceOptions {

    public static final String CONFIG_PREFIX = "arconia.observations.conventions.openinference.ai";

    /**
     * Whether to enable the OpenInference AI Semantic Conventions module.
     */
    private boolean enabled = true;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

}
