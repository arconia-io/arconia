package io.arconia.opentelemetry.autoconfigure.config;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.ssl.SslAutoConfiguration;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.ssl.SslBundles;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;

import io.arconia.opentelemetry.autoconfigure.OpenTelemetryProperties;
import io.arconia.opentelemetry.autoconfigure.exporter.ExporterType;
import io.arconia.opentelemetry.autoconfigure.exporter.OpenTelemetryExporterProperties;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.OpenTelemetryLoggingExporterProperties;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.OpenTelemetryMetricsExporterProperties;
import io.arconia.opentelemetry.autoconfigure.resource.OpenTelemetryResourceProperties;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.OpenTelemetryTracingExporterProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

/**
 * Integration tests for {@link OpenTelemetryEnvironmentPostProcessor}.
 */
class OpenTelemetryEnvironmentPostProcessorIT {

    private SpringApplication application;

    @TempDir
    File temp;

    @BeforeEach
    void setup() {
        this.application = new SpringApplication(Config.class);
        this.application.setWebApplicationType(WebApplicationType.NONE);
    }

    @AfterEach
    void cleanup() {
        System.clearProperty("arconia.otel.compatibility.environment-variable-specification");
        System.clearProperty("otel.sdk.disabled");
        System.clearProperty("otel.service.name");
        System.clearProperty("otel.logs.exporter");
        System.clearProperty("otel.metrics.exporter");
        System.clearProperty("otel.traces.exporter");
    }

    @Test
    void runWhenCompatibilityIsDisabledInSystemPropertiesShouldNotConvertProperties() {
        System.setProperty("arconia.otel.compatibility.environment-variable-specification", "false");
        System.setProperty("otel.sdk.disabled", "true");
        System.setProperty("otel.service.name", "test-service");
        System.setProperty("otel.logs.exporter", "otlp");
        System.setProperty("otel.metrics.exporter", "otlp");
        System.setProperty("otel.traces.exporter", "otlp");

        ConfigurableApplicationContext context = this.application.run();

        assertThat(context.getEnvironment().getProperty(OpenTelemetryProperties.CONFIG_PREFIX + ".enabled"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryResourceProperties.CONFIG_PREFIX + ".service-name"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryLoggingExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryTracingExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
    }

    @Test
    void runWhenCompatibilityIsDisabledInEnvironmentVariablesShouldNotConvertProperties() {
        ConfigurableEnvironment environment = new StandardEnvironment();
        Map<String, Object> envVars = new HashMap<>();
        envVars.put("ARCONIA_OTEL_COMPATIBILITY_ENVIRONMENT_VARIABLE_SPECIFICATION", "false");
        envVars.put("OTEL_SDK_DISABLED", "true");
        envVars.put("OTEL_SERVICE_NAME", "test-service");
        envVars.put("OTEL_LOGS_EXPORTER", "otlp");
        envVars.put("OTEL_METRICS_EXPORTER", "otlp");
        envVars.put("OTEL_TRACES_EXPORTER", "otlp");
        environment.getPropertySources().addFirst(new MapPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, envVars));
        this.application.setEnvironment(environment);

        ConfigurableApplicationContext context = this.application.run();

        assertThat(context.getEnvironment().getProperty(OpenTelemetryProperties.CONFIG_PREFIX + ".enabled"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryResourceProperties.CONFIG_PREFIX + ".service-name"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryLoggingExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryTracingExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
    }

    @Test
    void runWhenCompatibilityIsDisabledInCommandLineArgumentsShouldNotConvertProperties() {
        ConfigurableApplicationContext context = this.application.run(
            "--arconia.otel.compatibility.environment-variable-specification=false",
            "--otel.sdk.disabled=true",
            "--otel.service.name=test-service",
            "--otel.logs.exporter=otlp",
            "--otel.metrics.exporter=otlp",
            "--otel.traces.exporter=otlp"
        );

        assertThat(context.getEnvironment().getProperty(OpenTelemetryProperties.CONFIG_PREFIX + ".enabled"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryResourceProperties.CONFIG_PREFIX + ".service-name"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryLoggingExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryTracingExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
    }

    @Test
    void runWhenHasOtelPropertiesInSystemPropertiesShouldConvertToArconiaProperties() {
        System.setProperty("otel.sdk.disabled", "true");
        System.setProperty("otel.service.name", "test-service");
        System.setProperty("otel.logs.exporter", "otlp");
        System.setProperty("otel.metrics.exporter", "otlp");
        System.setProperty("otel.traces.exporter", "otlp");

        ConfigurableApplicationContext context = this.application.run();

        assertThat(context.getEnvironment().getProperty(OpenTelemetryProperties.CONFIG_PREFIX + ".enabled"))
            .isEqualTo("false");
        assertThat(context.getEnvironment().getProperty(OpenTelemetryResourceProperties.CONFIG_PREFIX + ".service-name"))
            .isEqualTo("test-service");
        assertThat(context.getEnvironment().getProperty(OpenTelemetryLoggingExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
        assertThat(context.getEnvironment().getProperty(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
        assertThat(context.getEnvironment().getProperty(OpenTelemetryTracingExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
    }

    @Test
    void runWhenHasOtelPropertiesInEnvironmentVariablesShouldConvertToArconiaProperties() {
        ConfigurableEnvironment environment = new StandardEnvironment();
        Map<String, Object> envVars = new HashMap<>();
        envVars.put("OTEL_SDK_DISABLED", "true");
        envVars.put("OTEL_SERVICE_NAME", "test-service");
        envVars.put("OTEL_LOGS_EXPORTER", "otlp");
        envVars.put("OTEL_METRICS_EXPORTER", "otlp");
        envVars.put("OTEL_TRACES_EXPORTER", "otlp");
        environment.getPropertySources().addFirst(new MapPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, envVars));
        this.application.setEnvironment(environment);

        ConfigurableApplicationContext context = this.application.run();

        assertThat(context.getEnvironment().getProperty(OpenTelemetryProperties.CONFIG_PREFIX + ".enabled"))
            .isEqualTo("false");
        assertThat(context.getEnvironment().getProperty(OpenTelemetryResourceProperties.CONFIG_PREFIX + ".service-name"))
            .isEqualTo("test-service");
        assertThat(context.getEnvironment().getProperty(OpenTelemetryLoggingExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
        assertThat(context.getEnvironment().getProperty(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
        assertThat(context.getEnvironment().getProperty(OpenTelemetryTracingExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
    }

    @Test
    void runWhenHasOtelPropertiesInCommandLineArgumentsShouldConvertToArconiaProperties() {
        ConfigurableApplicationContext context = this.application.run(
            "--otel.sdk.disabled=true",
            "--otel.service.name=test-service",
            "--otel.logs.exporter=otlp",
            "--otel.metrics.exporter=otlp",
            "--otel.traces.exporter=otlp"
        );

        assertThat(context.getEnvironment().getProperty(OpenTelemetryProperties.CONFIG_PREFIX + ".enabled"))
            .isEqualTo("false");
        assertThat(context.getEnvironment().getProperty(OpenTelemetryResourceProperties.CONFIG_PREFIX + ".service-name"))
            .isEqualTo("test-service");
        assertThat(context.getEnvironment().getProperty(OpenTelemetryLoggingExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
        assertThat(context.getEnvironment().getProperty(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
        assertThat(context.getEnvironment().getProperty(OpenTelemetryTracingExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
    }

    @Test
    void runWhenHasOtelPropertiesInApplicationPropertiesShouldConvertToArconiaProperties() {
        ConfigurableApplicationContext context = this.application.run(
            "--spring.config.location=classpath:application-otel.properties"
        );

        assertThat(context.getEnvironment().getProperty(OpenTelemetryProperties.CONFIG_PREFIX + ".enabled"))
            .isEqualTo("false");
        assertThat(context.getEnvironment().getProperty(OpenTelemetryResourceProperties.CONFIG_PREFIX + ".service-name"))
            .isEqualTo("test-service");
        assertThat(context.getEnvironment().getProperty(OpenTelemetryLoggingExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
        assertThat(context.getEnvironment().getProperty(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
        assertThat(context.getEnvironment().getProperty(OpenTelemetryTracingExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
    }

    @Test
    void runWhenHasOtelPropertiesInApplicationYamlShouldConvertToArconiaProperties() {
        ConfigurableApplicationContext context = this.application.run(
            "--spring.config.location=classpath:application-otel.yml"
        );

        assertThat(context.getEnvironment().getProperty(OpenTelemetryProperties.CONFIG_PREFIX + ".enabled"))
            .isEqualTo("false");
        assertThat(context.getEnvironment().getProperty(OpenTelemetryResourceProperties.CONFIG_PREFIX + ".service-name"))
            .isEqualTo("test-service");
        assertThat(context.getEnvironment().getProperty(OpenTelemetryLoggingExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
        assertThat(context.getEnvironment().getProperty(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
        assertThat(context.getEnvironment().getProperty(OpenTelemetryTracingExporterProperties.CONFIG_PREFIX + ".type"))
            .isEqualTo(ExporterType.OTLP.name());
    }

    @Test
    void runWhenCompatibilityIsDisabledInApplicationPropertiesShouldNotConvertProperties() {
        ConfigurableApplicationContext context = this.application.run(
            "--spring.config.location=classpath:application-otel-disabled.properties"
        );

        assertThat(context.getEnvironment().getProperty(OpenTelemetryProperties.CONFIG_PREFIX + ".enabled"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryResourceProperties.CONFIG_PREFIX + ".service-name"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryLoggingExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryTracingExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
    }

    @Test
    void runWhenCompatibilityIsDisabledInApplicationYamlShouldNotConvertProperties() {
        ConfigurableApplicationContext context = this.application.run(
            "--spring.config.location=classpath:application-otel-disabled.yml"
        );

        assertThat(context.getEnvironment().getProperty(OpenTelemetryProperties.CONFIG_PREFIX + ".enabled"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryResourceProperties.CONFIG_PREFIX + ".service-name"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryLoggingExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
        assertThat(context.getEnvironment().getProperty(OpenTelemetryTracingExporterProperties.CONFIG_PREFIX + ".type"))
            .isNull();
    }

    @Test
    void runWhenMapIsSetWithOtelAndArconiaPropertiesShouldMergeEntries() {
        ConfigurableApplicationContext context = this.application.run(
            "--otel.resource.attributes=k8s.pod.name=pod-1,team=platform",
            "--arconia.otel.resource.attributes.region=eu",
            "--arconia.otel.resource.attributes.team=payments",
            "--otel.exporter.otlp.headers=Authorization=Bearer%20token",
            "--arconia.otel.exporter.otlp.headers.x-tenant=acme"
        );

        Binder binder = Binder.get(context.getEnvironment());
        assertThat(binder.bind(OpenTelemetryResourceProperties.CONFIG_PREFIX + ".attributes", Bindable.mapOf(String.class, String.class)).get())
            .containsOnly(entry("k8s.pod.name", "pod-1"), entry("team", "platform"), entry("region", "eu"));
        assertThat(binder.bind(OpenTelemetryExporterProperties.CONFIG_PREFIX + ".otlp.headers", Bindable.mapOf(String.class, String.class)).get())
            .containsOnly(entry("Authorization", "Bearer token"), entry("x-tenant", "acme"));
    }

    @Test
    void runWithCertificateEnvironmentVariableShouldConfigureSslBundle() throws Exception {
        Path certificate = temp.toPath().resolve("ca.crt");
        try (InputStream inputStream = new ClassPathResource("ssl/ca.crt").getInputStream()) {
            Files.copy(inputStream, certificate);
        }
        ConfigurableEnvironment environment = new StandardEnvironment();
        Map<String, Object> envVars = new HashMap<>();
        envVars.put("OTEL_EXPORTER_OTLP_CERTIFICATE", certificate.toString());
        environment.getPropertySources().addFirst(new MapPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, envVars));
        SpringApplication sslApplication = new SpringApplication(SslBundlesConfig.class);
        sslApplication.setWebApplicationType(WebApplicationType.NONE);
        sslApplication.setEnvironment(environment);

        ConfigurableApplicationContext context = sslApplication.run();

        assertThat(context.getEnvironment().getProperty("arconia.otel.exporter.otlp.ssl.bundle")).isEqualTo("otel-exporter-otlp");
        SslBundle sslBundle = context.getBean(SslBundles.class).getBundle("otel-exporter-otlp");
        assertThat(sslBundle.getManagers().getTrustManagers()).isNotEmpty();
        context.close();
    }

    static class Config {

    }

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration(SslAutoConfiguration.class)
    static class SslBundlesConfig {

    }

}
