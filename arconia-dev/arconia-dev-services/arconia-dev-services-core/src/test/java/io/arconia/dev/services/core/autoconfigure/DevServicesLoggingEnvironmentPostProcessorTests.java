package io.arconia.dev.services.core.autoconfigure;

import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.DefaultPropertiesPropertySource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import io.arconia.core.bootstrap.BootstrapMode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevServicesLoggingEnvironmentPostProcessor}.
 */
class DevServicesLoggingEnvironmentPostProcessorTests {

    private final DevServicesLoggingEnvironmentPostProcessor postProcessor = new DevServicesLoggingEnvironmentPostProcessor();

    private final StandardEnvironment environment = new StandardEnvironment();

    @AfterEach
    void resetBootstrapMode() {
        System.clearProperty(BootstrapMode.SYSTEM_PROPERTY);
    }

    @Test
    void whenDevModeThenTestcontainersLogsWarningsOnly() {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, "dev");

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("logging.level.org.testcontainers")).isEqualTo("WARN");
        assertThat(environment.getPropertySources().get(DefaultPropertiesPropertySource.NAME)).isNotNull();
    }

    @ParameterizedTest
    @ValueSource(strings = { "test", "prod" })
    void whenNotDevModeThenTestcontainersLogsAreLeftAsTheyAre(String mode) {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, mode);

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("logging.level.org.testcontainers")).isNull();
    }

    @Test
    void whenDevServicesAreDisabledThenTestcontainersLogsAreLeftAsTheyAre() {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, "dev");
        environment.getPropertySources().addFirst(new MapPropertySource("application",
                Map.of("arconia.dev.services.enabled", "false")));

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("logging.level.org.testcontainers")).isNull();
    }

    @Test
    void whenTheApplicationSetsTheLevelThenItIsKept() {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, "dev");
        environment.getPropertySources().addFirst(new MapPropertySource("application",
                Map.of("logging.level.org.testcontainers", "INFO")));

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("logging.level.org.testcontainers")).isEqualTo("INFO");
        assertThat(environment.getPropertySources().get(DefaultPropertiesPropertySource.NAME)).isNull();
    }

    @Test
    void whenTheApplicationHasDefaultPropertiesThenTheyAreKept() {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, "dev");
        DefaultPropertiesPropertySource.addOrMerge(Map.of("server.port", "8081"), environment.getPropertySources());

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("server.port")).isEqualTo("8081");
        assertThat(environment.getProperty("logging.level.org.testcontainers")).isEqualTo("WARN");
    }

    @Test
    void whenTheApplicationSetsTheLevelAsADefaultPropertyThenItIsKept() {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, "dev");
        DefaultPropertiesPropertySource.addOrMerge(Map.of("logging.level.org.testcontainers", "DEBUG"),
                environment.getPropertySources());

        postProcessor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(environment.getProperty("logging.level.org.testcontainers")).isEqualTo("DEBUG");
    }

}
