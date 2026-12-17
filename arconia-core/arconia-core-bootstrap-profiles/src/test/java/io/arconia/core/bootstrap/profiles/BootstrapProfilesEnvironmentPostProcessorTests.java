package io.arconia.core.bootstrap.profiles;

import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.env.DefaultPropertiesPropertySource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.aot.AbstractAotProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Environment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.SimpleCommandLinePropertySource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.ActiveProfiles;

import io.arconia.core.bootstrap.BootstrapMode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link BootstrapProfilesEnvironmentPostProcessor}.
 */
@ExtendWith(OutputCaptureExtension.class)
@TestMethodOrder(MethodOrderer.Random.class)
class BootstrapProfilesEnvironmentPostProcessorTests {

    private final BootstrapProfilesEnvironmentPostProcessor processor = new BootstrapProfilesEnvironmentPostProcessor(Supplier::get);

    // BOOTSTRAP MODE

    @Test
    void shouldLogBootstrapModeDuringApplicationStartup(CapturedOutput output) {
        // Runs the full startup, where Spring Boot suppresses any logging until the logging system is initialized.
        var application = new SpringApplication(TestConfig.class);
        application.setWebApplicationType(WebApplicationType.NONE);

        application.run().close();

        assertThat(output).contains("The application is running in test mode");
    }

    @Test
    void shouldWarnWhenBootstrapModeIsInvalid(CapturedOutput output) {
        postProcess("invalid", new MockEnvironment());

        assertThat(output).contains("Invalid bootstrap mode: 'invalid'. Supported values: dev, test, prod. Defaulting to prod mode.");
    }

    @Test
    void shouldNotWarnWhenBootstrapModeIsTestDuringAotProcessing(CapturedOutput output) {
        // The mode detected when Spring AOT processes the tests.
        System.setProperty(AbstractAotProcessor.AOT_PROCESSING, "true");
        try {
            processor.postProcessEnvironment(new MockEnvironment(), new SpringApplication());
        } finally {
            System.clearProperty(AbstractAotProcessor.AOT_PROCESSING);
        }

        assertThat(output).contains("The application is running in test mode");
        assertThat(output).doesNotContain("while Spring AOT processing is running");
    }

    @Test
    void shouldWarnWhenBootstrapModeIsDevDuringAotProcessing(CapturedOutput output) {
        System.setProperty(AbstractAotProcessor.AOT_PROCESSING, "true");
        try {
            postProcess("dev", new MockEnvironment());
        } finally {
            System.clearProperty(AbstractAotProcessor.AOT_PROCESSING);
        }

        assertThat(output).contains("The bootstrap mode is set to dev while Spring AOT processing is running.");
    }

    @Test
    void shouldNotWarnWhenBootstrapModeIsDevOutsideAotProcessing(CapturedOutput output) {
        postProcess("dev", new MockEnvironment());

        assertThat(output).contains("The application is running in dev mode");
        assertThat(output).doesNotContain("while Spring AOT processing is running");
    }

    // PROFILES

    @ParameterizedTest
    @ValueSource(strings = { "dev", "test" })
    void shouldAddDefaultProfile(String mode) {
        var environment = postProcess(mode, new MockEnvironment());

        assertThat(environment.getActiveProfiles()).containsExactly(mode);
    }

    @ParameterizedTest
    @ValueSource(strings = { "dev", "test" })
    void shouldAddCustomProfile(String mode) {
        var environment = postProcess(mode, new MockEnvironment()
                .withProperty(profilesProperty(mode), "custom"));

        assertThat(environment.getActiveProfiles()).containsExactly("custom");
    }

    @ParameterizedTest
    @ValueSource(strings = { "dev", "test" })
    void shouldAddMultipleProfilesInOrder(String mode) {
        var environment = postProcess(mode, new MockEnvironment()
                .withProperty(profilesProperty(mode), "custom1, \ncustom2,custom3"));

        assertThat(environment.getActiveProfiles()).containsExactly("custom1", "custom2", "custom3");
    }

    @ParameterizedTest
    @ValueSource(strings = { "dev", "test" })
    void shouldAddIndexedProfiles(String mode) {
        var environment = postProcess(mode, new MockEnvironment()
                .withProperty(profilesProperty(mode) + "[0]", "custom1")
                .withProperty(profilesProperty(mode) + "[1]", "custom2"));

        assertThat(environment.getActiveProfiles()).containsExactly("custom1", "custom2");
    }

    @ParameterizedTest
    @ValueSource(strings = { "dev", "test" })
    void shouldFilterEmptyProfilesInList(String mode) {
        var environment = postProcess(mode, new MockEnvironment()
                .withProperty(profilesProperty(mode), "custom1,,custom2, ,custom3"));

        assertThat(environment.getActiveProfiles()).containsExactly("custom1", "custom2", "custom3");
    }

    @ParameterizedTest
    @ValueSource(strings = { "dev", "test" })
    void shouldFilterEmptyIndexedProfiles(String mode) {
        var environment = postProcess(mode, new MockEnvironment()
                .withProperty(profilesProperty(mode) + "[0]", "")
                .withProperty(profilesProperty(mode) + "[1]", "custom"));

        assertThat(environment.getActiveProfiles()).containsExactly("custom");
    }

    @ParameterizedTest
    @ValueSource(strings = { "dev", "test" })
    void shouldNotAddProfileWhenEmpty(String mode) {
        var environment = postProcess(mode, new MockEnvironment()
                .withProperty(profilesProperty(mode), ""));

        assertThat(environment.getActiveProfiles()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = { "dev", "test" })
    void shouldNotAddProfilesWhenDisabled(String mode) {
        var environment = postProcess(mode, new MockEnvironment()
                .withProperty("arconia.bootstrap.profiles.enabled", "false"));

        assertThat(environment.getActiveProfiles()).isEmpty();
    }

    @Test
    void shouldOnlyAddProfilesOfCurrentMode() {
        var environment = postProcess("dev", new MockEnvironment()
                .withProperty("arconia.bootstrap.profiles.test", "custom"));

        assertThat(environment.getActiveProfiles()).containsExactly("dev");
    }

    @Test
    void shouldAddNoProfileWhenProductionMode() {
        var environment = postProcess("prod", new MockEnvironment()
                .withProperty("arconia.bootstrap.profiles.dev", "custom-dev")
                .withProperty("arconia.bootstrap.profiles.test", "custom-test"));

        assertThat(environment.getActiveProfiles()).isEmpty();
    }

    @Test
    void shouldAddModeProfilesBeforeProgrammaticallySetProfiles() {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("custom");

        postProcess("dev", environment);

        assertThat(environment.getActiveProfiles()).containsExactly("dev", "custom");
    }

    @Test
    void shouldKeepOrderOfProgrammaticallySetProfilesIncludingModeProfile() {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("custom", "dev");

        postProcess("dev", environment);

        assertThat(environment.getActiveProfiles()).containsExactly("custom", "dev");
    }

    @ParameterizedTest
    @ValueSource(strings = { "dev", "test" })
    void shouldNotAddAlreadyActiveProfile(String mode) {
        var environment = postProcess(mode, new MockEnvironment()
                .withProperty("spring.profiles.active", "custom")
                .withProperty(profilesProperty(mode), "custom"));

        assertThat(environment.getActiveProfiles()).containsExactly("custom");
    }

    @Test
    void shouldNotAddAlreadyActiveIndexedProfile() {
        var environment = postProcess("dev", new MockEnvironment()
                .withProperty("spring.profiles.active[0]", "custom")
                .withProperty("arconia.bootstrap.profiles.dev", "custom"));

        // The indexed declaration is only visible through the Binder. Since the profile
        // is recognized as already declared, the post-processor adds nothing on top.
        assertThat(environment.getActiveProfiles()).isEmpty();
    }

    // PROPERTY SOURCES

    @Test
    void shouldPreferCommandLineArgumentsOverOtherSources() {
        var environment = new MockEnvironment().withProperty("arconia.bootstrap.profiles.dev", "other-dev");
        environment.getPropertySources().addFirst(new SimpleCommandLinePropertySource("--arconia.bootstrap.profiles.dev=cli-dev"));

        postProcess("dev", environment);

        assertThat(environment.getActiveProfiles()).containsExactly("cli-dev");
    }

    @Test
    void shouldActivateProfilesFromBootstrapConfigurationFile() {
        var environment = postProcess("dev", new MockEnvironment(), applicationWithBootstrapFile("arconia.bootstrap.profiles.dev=file-dev"));

        assertThat(environment.getActiveProfiles()).containsExactly("file-dev");
        assertThat(environment.getPropertySources().contains(BootstrapProfilesEnvironmentPostProcessor.PROPERTY_SOURCE_NAME)).isTrue();
    }

    @Test
    void shouldPreferOtherSourcesOverBootstrapConfigurationFile() {
        var environment = postProcess("dev", new MockEnvironment().withProperty("arconia.bootstrap.profiles.dev", "other-dev"),
                applicationWithBootstrapFile("arconia.bootstrap.profiles.dev=file-dev"));

        assertThat(environment.getActiveProfiles()).containsExactly("other-dev");
    }

    @Test
    void shouldPreferBootstrapConfigurationFileOverDefaultProperties() {
        var environment = new MockEnvironment();
        environment.getPropertySources().addLast(new MapPropertySource(DefaultPropertiesPropertySource.NAME,
                Map.of("arconia.bootstrap.profiles.dev", "default-dev")));

        postProcess("dev", environment, applicationWithBootstrapFile("arconia.bootstrap.profiles.dev=file-dev"));

        assertThat(environment.getActiveProfiles()).containsExactly("file-dev");
    }

    @Test
    void shouldIgnoreUnsupportedPropertiesInBootstrapConfigurationFile(CapturedOutput output) {
        var environment = postProcess("dev", new MockEnvironment(), applicationWithBootstrapFile("""
                arconia.bootstrap.profiles.dev[0]=file-dev
                arconia.bootstrap.mode=prod
                server.port=9090
                """));

        assertThat(environment.getActiveProfiles()).containsExactly("file-dev");
        assertThat(environment.containsProperty("server.port")).isFalse();
        assertThat(environment.containsProperty("arconia.bootstrap.mode")).isFalse();
        assertThat(output)
                .contains("The 'server.port' property is not supported in the META-INF/arconia-bootstrap.properties file and is ignored.")
                .contains("The 'arconia.bootstrap.mode' property is not supported in the META-INF/arconia-bootstrap.properties file and is ignored.")
                .doesNotContain("The 'arconia.bootstrap.profiles.dev[0]' property is not supported");
    }

    @Test
    void shouldLoadBootstrapConfigurationFileOnceWhenEnvironmentIsProcessedAgain(CapturedOutput output) {
        // As when the same environment is given to more than one application with setEnvironment().
        var environment = new MockEnvironment();
        var application = applicationWithBootstrapFile("""
                arconia.bootstrap.profiles.dev=file-dev
                server.port=9090
                """);

        postProcess("dev", environment, application);
        postProcess("dev", environment, application);

        assertThat(output).containsOnlyOnce("The 'server.port' property is not supported");
    }

    @Test
    void shouldNotLoadBootstrapConfigurationFileWhenProductionMode(CapturedOutput output) {
        var environment = postProcess("prod", new MockEnvironment(), applicationWithBootstrapFile("""
                arconia.bootstrap.profiles.dev=file-dev
                server.port=9090
                """));

        assertThat(environment.getPropertySources().contains(BootstrapProfilesEnvironmentPostProcessor.PROPERTY_SOURCE_NAME)).isFalse();
        assertThat(output).doesNotContain("is not supported in the");
    }

    // APPLICATION STARTUP

    @Test
    void shouldLoadProfileSpecificConfigurationDuringApplicationStartup() {
        try (var context = run("dev", "--spring.config.name=bootstrap-profiles")) {
            assertThat(context.getEnvironment().getActiveProfiles()).containsExactly("dev");
            assertThat(context.getEnvironment().getProperty("greeting")).isEqualTo("dev");
        }
    }

    @Test
    void shouldGivePrecedenceToUserProfilesDuringApplicationStartup() {
        try (var context = run("dev", "--spring.config.name=bootstrap-profiles", "--spring.profiles.active=local")) {
            assertThat(context.getEnvironment().getActiveProfiles()).containsExactly("dev", "local");
            assertThat(context.getEnvironment().getProperty("greeting")).isEqualTo("local");
            assertThat(context.getEnvironment().getProperty("dev.only")).isEqualTo("true");
        }
    }

    @Test
    void shouldAddModeProfilesBeforeProfilesActivatedInApplicationConfiguration() {
        try (var context = run("dev", "--spring.config.name=profiles-in-config")) {
            assertThat(context.getEnvironment().getActiveProfiles()).containsExactly("dev", "local");
        }
    }

    @Nested
    @SpringBootTest(classes = TestConfig.class)
    @ActiveProfiles("custom")
    class WhenTestActivatesProfiles {

        @Autowired
        Environment environment;

        @Test
        void shouldAddModeProfilesBeforeTestProfiles() {
            assertThat(environment.getActiveProfiles()).containsExactly("test", "custom");
        }

    }

    /**
     * Runs the post-processor with the given bootstrap mode set explicitly.
     */
    private <E extends ConfigurableEnvironment> E postProcess(String mode, E environment) {
        return postProcess(mode, environment, new SpringApplication());
    }

    private <E extends ConfigurableEnvironment> E postProcess(String mode, E environment, SpringApplication application) {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, mode);
        try {
            processor.postProcessEnvironment(environment, application);
        } finally {
            System.clearProperty(BootstrapMode.SYSTEM_PROPERTY);
        }
        return environment;
    }

    /**
     * Runs the full startup with the given bootstrap mode set explicitly.
     */
    private static ConfigurableApplicationContext run(String mode, String... args) {
        var application = new SpringApplication(TestConfig.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, mode);
        try {
            return application.run(args);
        } finally {
            System.clearProperty(BootstrapMode.SYSTEM_PROPERTY);
        }
    }

    private static String profilesProperty(String mode) {
        return "arconia.bootstrap.profiles.%s".formatted(mode);
    }

    private static SpringApplication applicationWithBootstrapFile(String content) {
        return new SpringApplication(new DefaultResourceLoader(BootstrapConfigurationFileTests.classLoaderWithBootstrapFile(content)));
    }

    @Configuration(proxyBeanMethods = false)
    static class TestConfig {
    }

}
