package io.arconia.observation.opentelemetry.autoconfigure;

import java.util.Map;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Makes the OpenTelemetry Semantic Conventions the default for the Spring Boot
 * {@value #CONVENTIONS_PROPERTY} property, which turns on the conventions applied
 * by both Spring Boot and Arconia.
 * <p>
 * The default is added only when the application doesn't set the property anywhere,
 * so it never takes precedence over a value of the application, including the default
 * properties of {@link SpringApplication}. It runs after the configuration files are loaded,
 * so that the values set there are visible.
 */
class OpenTelemetryConventionsEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String CONVENTIONS_PROPERTY = "management.observations.conventions";

    static final String PROPERTY_SOURCE_NAME = "arconia-opentelemetry-conventions-defaults";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.containsProperty(CONVENTIONS_PROPERTY)
                || environment.getPropertySources().contains(PROPERTY_SOURCE_NAME)) {
            return;
        }
        environment.getPropertySources().addLast(
                new MapPropertySource(PROPERTY_SOURCE_NAME, Map.of(CONVENTIONS_PROPERTY, "open-telemetry")));
    }

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER + 1;
    }

}
