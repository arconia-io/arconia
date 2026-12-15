package io.arconia.openfeature.autoconfigure;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for OpenFeature.
 */
@ConfigurationProperties(prefix = OpenFeatureProperties.CONFIG_PREFIX)
public class OpenFeatureProperties {

    public static final String CONFIG_PREFIX = "arconia.openfeature";

    /**
     * Names of the providers to use. Required when several providers are available.
     * With several names, a flag gets its value from the first provider that knows it.
     */
    private List<String> provider = new ArrayList<>();

    /**
     * What the application does at startup while the provider initializes.
     */
    private Startup startup = Startup.AWAIT;

    public List<String> getProvider() {
        return provider;
    }

    public void setProvider(List<String> provider) {
        this.provider = provider;
    }

    public Startup getStartup() {
        return startup;
    }

    public void setStartup(Startup startup) {
        this.startup = startup;
    }

    /**
     * What the application does at startup while the provider initializes.
     */
    public enum Startup {

        /**
         * Wait for the provider. If it fails to initialize, the application starts anyway
         * and flags evaluate to their default values until the provider recovers.
         */
        AWAIT,

        /**
         * Don't wait for the provider, which initializes in the background. Flags evaluate
         * to their default values until it is ready.
         */
        BACKGROUND,

        /**
         * Wait for the provider, and fail the startup if it fails to initialize.
         */
        FAIL_FAST

    }

}
