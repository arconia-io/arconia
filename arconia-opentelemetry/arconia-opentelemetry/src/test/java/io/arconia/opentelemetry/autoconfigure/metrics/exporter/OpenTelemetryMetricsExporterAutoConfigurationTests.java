package io.arconia.opentelemetry.autoconfigure.metrics.exporter;

import java.time.Duration;
import java.util.Map;

import io.opentelemetry.sdk.metrics.SdkMeterProvider;
import io.opentelemetry.sdk.metrics.SdkMeterProviderBuilder;
import io.opentelemetry.sdk.metrics.export.CardinalityLimitSelector;
import io.opentelemetry.sdk.metrics.export.MetricExporter;
import io.opentelemetry.sdk.metrics.export.PeriodicMetricReader;
import io.opentelemetry.sdk.testing.exporter.InMemoryMetricExporter;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.util.ReflectionTestUtils;

import io.arconia.opentelemetry.autoconfigure.exporter.OpenTelemetryExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.OpenTelemetryMeterProviderBuilderCustomizer;
import io.arconia.opentelemetry.autoconfigure.metrics.OpenTelemetryMetricsProperties;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.console.ConsoleMetricsExporterConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.otlp.OtlpMetricsExporterConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryMetricsExporterAutoConfiguration}.
 */
class OpenTelemetryMetricsExporterAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenTelemetryExporterAutoConfiguration.class,
                OpenTelemetryMetricsExporterAutoConfiguration.class))
            .withBean(CardinalityLimitSelector.class, CardinalityLimitSelector::defaultCardinalityLimitSelector)
            .withBean(OpenTelemetryMetricsProperties.class, OpenTelemetryMetricsProperties::new);

    @Test
    void autoConfigurationNotActivatedWhenOpenTelemetryDisabled() {
        contextRunner
            .withPropertyValues("arconia.otel.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(OpenTelemetryMetricsExporterAutoConfiguration.class));
    }

    @Test
    void autoConfigurationNotActivatedWhenMetricsDisabled() {
        contextRunner
            .withPropertyValues("arconia.otel.metrics.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(OpenTelemetryMetricsExporterAutoConfiguration.class));
    }

    @Test
    void configurationPropertiesEnabled() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(OpenTelemetryMetricsExporterProperties.class);
            assertThat(context).hasSingleBean(OpenTelemetryMetricsExporterAutoConfiguration.class);
        });
    }

    @Test
    void periodicMetricReadersConfiguredWithIntervalAndExportTimeout() {
        contextRunner
                .withBean(MetricExporter.class, InMemoryMetricExporter::create)
                .withPropertyValues(
                        "arconia.otel.metrics.exporter.type=none",
                        "arconia.otel.metrics.exporter.interval=10s",
                        "arconia.otel.metrics.exporter.export-timeout=4s"
                )
                .run(context -> {
                    SdkMeterProviderBuilder builder = SdkMeterProvider.builder();
                    context.getBean(OpenTelemetryMeterProviderBuilderCustomizer.class).customize(builder);

                    Map<?, ?> metricReaders = (Map<?, ?>) ReflectionTestUtils.getField(builder, "metricReaders");
                    assertThat(metricReaders).hasSize(1);
                    Object metricReader = metricReaders.keySet().iterator().next();
                    assertThat(metricReader).isInstanceOf(PeriodicMetricReader.class)
                            .hasFieldOrPropertyWithValue("intervalNanos", Duration.ofSeconds(10).toNanos())
                            .hasFieldOrPropertyWithValue("exporterTimeoutNanos", Duration.ofSeconds(4).toNanos());
                    ((PeriodicMetricReader) metricReader).close();
                });
    }

    @Test
    void periodicMetricReadersConfiguredWithPlatformThreads() {
        contextRunner
                .withPropertyValues(
                        "arconia.otel.metrics.exporter.interval=10s",
                        "spring.threads.virtual.enabled=false"
                )
                .run(context -> {
                    assertThat(context).getBeanNames(OpenTelemetryMeterProviderBuilderCustomizer.class)
                            .containsExactly("openTelemetryPeriodicMetricReaders");
                });
    }

    @Test
    void periodicMetricReadersConfiguredWithVirtualThreads() {
        contextRunner
                .withPropertyValues(
                        "arconia.otel.metrics.exporter.interval=10s",
                        "spring.threads.virtual.enabled=true"
                )
                .run(context -> {
                    assertThat(context).getBeanNames(OpenTelemetryMeterProviderBuilderCustomizer.class)
                            .containsExactly("openTelemetryPeriodicMetricReaders");
                });
    }

    @Test
    void consoleExporterConfigurationImportedWhenEnabled() {
        contextRunner
            .withPropertyValues("arconia.otel.metrics.exporter.type=console")
            .run(context -> {
                assertThat(context).hasSingleBean(ConsoleMetricsExporterConfiguration.class);
                assertThat(context).doesNotHaveBean(OtlpMetricsExporterConfiguration.class);
            });
    }

    @Test
    void otlpExporterConfigurationImportedWhenDefault() {
        contextRunner.run(context -> {
            assertThat(context).doesNotHaveBean(ConsoleMetricsExporterConfiguration.class);
            assertThat(context).hasSingleBean(OtlpMetricsExporterConfiguration.class);
        });
    }

    @Test
    void otlpExporterConfigurationImportedWhenEnabled() {
        contextRunner
            .withPropertyValues("arconia.otel.metrics.exporter.type=otlp")
            .run(context -> {
                assertThat(context).doesNotHaveBean(ConsoleMetricsExporterConfiguration.class);
                assertThat(context).hasSingleBean(OtlpMetricsExporterConfiguration.class);
            });
    }

}
