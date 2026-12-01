package io.arconia.observation.opentelemetry.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.instrumentation.http.OpenTelemetryHttpOptions;

/**
 * Configuration properties for the OpenTelemetry Semantic Conventions.
 */
@Incubating
@ConfigurationProperties(prefix = OpenTelemetryConventionsProperties.CONFIG_PREFIX)
public class OpenTelemetryConventionsProperties {

    public static final String CONFIG_PREFIX = "arconia.observations.conventions.opentelemetry";

    /**
     * Configuration for HTTP semantic conventions.
     */
    @NestedConfigurationProperty
    private final OpenTelemetryHttpOptions http = new OpenTelemetryHttpOptions();

    public OpenTelemetryHttpOptions getHttp() {
        return http;
    }

}
