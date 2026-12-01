package io.arconia.observation.opentelemetry.autoconfigure;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.DefaultPropertiesPropertySource;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryConventionsEnvironmentPostProcessor}.
 */
class OpenTelemetryConventionsEnvironmentPostProcessorTests {

    private static final String PROPERTY = "management.observations.conventions";

    private final OpenTelemetryConventionsEnvironmentPostProcessor postProcessor = new OpenTelemetryConventionsEnvironmentPostProcessor();

    private final StandardEnvironment environment = new StandardEnvironment();

    @Test
    void setsOpenTelemetryConventionsByDefault() {
        postProcess();

        assertThat(environment.getProperty(PROPERTY)).isEqualTo("open-telemetry");
    }

    @Test
    void keepsConventionsSetByApplication() {
        environment.getPropertySources().addFirst(new MapPropertySource("application", Map.of(PROPERTY, "micrometer")));

        postProcess();

        assertThat(environment.getProperty(PROPERTY)).isEqualTo("micrometer");
        assertThat(environment.getPropertySources().contains(OpenTelemetryConventionsEnvironmentPostProcessor.PROPERTY_SOURCE_NAME)).isFalse();
    }

    @Test
    void keepsConventionsSetByEnvironmentVariable() {
        environment.getPropertySources().addFirst(new SystemEnvironmentPropertySource("env",
                Map.of("MANAGEMENT_OBSERVATIONS_CONVENTIONS", "micrometer")));

        postProcess();

        assertThat(environment.getProperty(PROPERTY)).isEqualTo("micrometer");
    }

    @Test
    void keepsConventionsSetInDefaultProperties() {
        DefaultPropertiesPropertySource.addOrMerge(Map.of(PROPERTY, "micrometer"), environment.getPropertySources());

        postProcess();

        DefaultPropertiesPropertySource.moveToEnd(environment);
        assertThat(environment.getProperty(PROPERTY)).isEqualTo("micrometer");
    }

    @Test
    void isRegisteredForSpringApplication() {
        SpringApplication application = new SpringApplication(EmptyConfiguration.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        try (ConfigurableApplicationContext context = application.run()) {
            assertThat(context.getEnvironment().getProperty(PROPERTY)).isEqualTo("open-telemetry");
        }
    }

    private void postProcess() {
        ConfigurationPropertySources.attach(environment);
        postProcessor.postProcessEnvironment(environment, new SpringApplication());
    }

    @Configuration(proxyBeanMethods = false)
    static class EmptyConfiguration {
    }

}
