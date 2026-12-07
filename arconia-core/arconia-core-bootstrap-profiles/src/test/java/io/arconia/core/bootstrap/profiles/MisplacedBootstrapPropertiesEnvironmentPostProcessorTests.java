package io.arconia.core.bootstrap.profiles;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link MisplacedBootstrapPropertiesEnvironmentPostProcessor}.
 */
@ExtendWith(OutputCaptureExtension.class)
class MisplacedBootstrapPropertiesEnvironmentPostProcessorTests {

    private static final String CONFIG_FILE_SOURCE_NAME = "Config resource 'class path resource [application.yml]' via location 'optional:classpath:/'";

    private final MisplacedBootstrapPropertiesEnvironmentPostProcessor processor = new MisplacedBootstrapPropertiesEnvironmentPostProcessor(Supplier::get);

    @Test
    void shouldWarnWhenProfilesPropertyInApplicationConfiguration(CapturedOutput output) {
        var environment = environmentWithConfigFileProperties(Map.of("arconia.bootstrap.profiles.dev", "custom-dev"));

        processor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(output).contains("The 'arconia.bootstrap.profiles.dev' property was found in");
    }

    @Test
    void shouldWarnWhenEnabledPropertyInApplicationConfiguration(CapturedOutput output) {
        var environment = environmentWithConfigFileProperties(Map.of("arconia.bootstrap.profiles.enabled", "false"));

        processor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(output).contains("The 'arconia.bootstrap.profiles.enabled' property was found in");
    }

    @Test
    void shouldWarnWhenIndexedProfilesPropertyInApplicationConfiguration(CapturedOutput output) {
        var environment = environmentWithConfigFileProperties(Map.of("arconia.bootstrap.profiles.dev[0]", "custom-dev"));

        processor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(output).contains("The 'arconia.bootstrap.profiles.dev' property was found in");
    }

    @Test
    void shouldNotWarnWhenPropertyInOtherSources(CapturedOutput output) {
        var environment = new MockEnvironment().withProperty("arconia.bootstrap.profiles.dev", "custom-dev");

        processor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(output).doesNotContain("arconia.bootstrap.profiles.dev");
    }

    @Test
    void shouldNotWarnWhenNothingIsSet(CapturedOutput output) {
        processor.postProcessEnvironment(new MockEnvironment(), new SpringApplication());

        assertThat(output).doesNotContain("was found in");
    }

    @Test
    void shouldWarnWhenModePropertyInApplicationConfiguration(CapturedOutput output) {
        var environment = new MockEnvironment().withProperty("arconia.bootstrap.mode", "dev");

        processor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(output).contains("The 'arconia.bootstrap.mode' property was found in an unsupported location (mockProperties)");
    }

    @Test
    void shouldWarnWhenModePropertyHasUnresolvablePlaceholder(CapturedOutput output) {
        var environment = new MockEnvironment().withProperty("arconia.bootstrap.mode", "${missing}");

        processor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(output).contains("The 'arconia.bootstrap.mode' property was found in an unsupported location (mockProperties)");
    }

    @Test
    void shouldNotWarnWhenModeIsSystemProperty(CapturedOutput output) {
        var environment = new StandardEnvironment();
        environment.getPropertySources().replace(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME, new MapPropertySource(
                StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME, Map.of("arconia.bootstrap.mode", "dev")));
        // Spring Boot attaches this source at startup. It exposes the properties of all the other ones.
        ConfigurationPropertySources.attach(environment);

        processor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(output).doesNotContain("arconia.bootstrap.mode");
    }

    @Test
    void shouldNotWarnWhenModeIsEnvironmentVariable(CapturedOutput output) {
        var environment = new StandardEnvironment();
        environment.getPropertySources().replace(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, new SystemEnvironmentPropertySource(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, Map.of("ARCONIA_BOOTSTRAP_MODE", "dev")));
        ConfigurationPropertySources.attach(environment);

        processor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(output).doesNotContain("arconia.bootstrap.mode");
    }

    @Test
    void shouldWarnWhenModeIsAlsoInApplicationConfiguration(CapturedOutput output) {
        var environment = environmentWithConfigFileProperties(Map.of("arconia.bootstrap.mode", "prod"));
        environment.getPropertySources().replace(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME, new MapPropertySource(
                StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME, Map.of("arconia.bootstrap.mode", "dev")));

        processor.postProcessEnvironment(environment, new SpringApplication());

        assertThat(output).contains("The 'arconia.bootstrap.mode' property was found in an unsupported location (" + CONFIG_FILE_SOURCE_NAME + ")");
    }

    @Test
    void shouldLogWarningDuringApplicationStartup(CapturedOutput output) {
        // Runs the full startup, where Spring Boot suppresses any logging until the logging system is initialized.
        var application = new SpringApplication(TestConfig.class);
        application.setWebApplicationType(WebApplicationType.NONE);

        application.run("--arconia.bootstrap.mode=dev").close();

        assertThat(output).contains("The 'arconia.bootstrap.mode' property was found in an unsupported location (commandLineArgs)");
    }

    @Test
    void shouldWarnWhenProfilesPropertyInConfigurationFileLoadedBySpringBoot(CapturedOutput output) {
        // Guards the name Spring Boot gives to the property sources loaded from configuration files.
        var application = new SpringApplication(TestConfig.class);
        application.setWebApplicationType(WebApplicationType.NONE);

        application.run("--spring.config.name=misplaced-bootstrap").close();

        assertThat(output).contains("The 'arconia.bootstrap.profiles.dev' property was found in "
                + "Config resource 'class path resource [misplaced-bootstrap.properties]'");
    }

    @Test
    void shouldWarnWhenProfilesPropertyInConfigurationTreeLoadedBySpringBoot(@TempDir Path configTree, CapturedOutput output) throws IOException {
        // Guards the name Spring Boot gives to the property sources loaded from configuration trees.
        Files.writeString(configTree.resolve("arconia.bootstrap.profiles.dev"), "custom");
        var application = new SpringApplication(TestConfig.class);
        application.setWebApplicationType(WebApplicationType.NONE);

        application.run("--spring.config.import=configtree:" + configTree.toUri().getPath()).close();

        assertThat(output).contains("The 'arconia.bootstrap.profiles.dev' property was found in Config tree '");
    }

    private static StandardEnvironment environmentWithConfigFileProperties(Map<String, Object> properties) {
        var environment = new StandardEnvironment();
        environment.getPropertySources().addLast(new MapPropertySource(CONFIG_FILE_SOURCE_NAME, properties));
        return environment;
    }

    @Configuration(proxyBeanMethods = false)
    static class TestConfig {
    }

}
