package io.arconia.opentelemetry.micrometer.metrics.autoconfigure;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import io.micrometer.core.instrument.Clock;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.composite.CompositeMeterRegistry;
import io.micrometer.core.instrument.config.NamingConvention;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.micrometer.v1_5.OpenTelemetryMeterRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.util.ReflectionUtils;

import io.arconia.opentelemetry.autoconfigure.OpenTelemetryAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.exporter.OpenTelemetryExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.OpenTelemetryMetricsAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.OpenTelemetryMetricsExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.OpenTelemetryMetricsExporterProperties;
import io.arconia.opentelemetry.autoconfigure.resource.OpenTelemetryResourceAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link MicrometerMetricsOpenTelemetryBridgeAutoConfiguration}.
 */
class MicrometerMetricsOpenTelemetryBridgeAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MicrometerMetricsOpenTelemetryBridgeAutoConfiguration.class))
            .withBean(Clock.class, () -> Clock.SYSTEM)
            .withBean(OpenTelemetry.class, OpenTelemetry::noop)
            .withBean(OpenTelemetryMetricsExporterProperties.class, () -> {
                OpenTelemetryMetricsExporterProperties properties = new OpenTelemetryMetricsExporterProperties();
                properties.setInterval(Duration.ofSeconds(5));
                return properties;
            });

    @Test
    void autoConfigurationNotActivatedWhenOpenTelemetryDisabled() {
        contextRunner
                .withPropertyValues("arconia.otel.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(MeterRegistry.class));
    }

    @Test
    void autoConfigurationNotActivatedWhenMetricsDisabled() {
        contextRunner
                .withPropertyValues("arconia.otel.metrics.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(MeterRegistry.class));
    }

    @Test
    void autoConfigurationNotActivatedWhenBridgeDisabled() {
        contextRunner
                .withPropertyValues("arconia.otel.metrics.micrometer-bridge.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(MeterRegistry.class));
    }

    @Test
    void autoConfigurationNotActivatedWhenMetricsExportDisabled() {
        contextRunner
                .withPropertyValues("arconia.otel.metrics.exporter.type=none")
                .run(context -> assertThat(context).doesNotHaveBean(MeterRegistry.class));
    }

    /**
     * The property of the Micrometer Registry OTLP has no say here: setting it without
     * adding that registry must not stop the export of the Micrometer metrics.
     */
    @Test
    void autoConfigurationActivatedWhateverTheRegistryOtlpPropertyIs() {
        contextRunner
                .withPropertyValues("arconia.otel.exporter.otlp.micrometer.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(OpenTelemetryMeterRegistry.class));
    }

    @Test
    void meterRegistryAvailableWithDefaultConfiguration() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(Clock.class);
            assertThat(context).hasSingleBean(OpenTelemetry.class);

            MeterRegistry registry = context.getBean(SimpleMeterRegistry.class);
            assertThat(registry).isNotNull();
            registry = context.getBean(OpenTelemetryMeterRegistry.class);
            assertThat(registry).isNotNull();
        });
    }

    @Test
    void meterRegistryAvailableWithOpenTelemetryAutoConfigurations() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(MetricsAutoConfiguration.class, CompositeMeterRegistryAutoConfiguration.class,
                        OpenTelemetryAutoConfiguration.class,
                        OpenTelemetryResourceAutoConfiguration.class, OpenTelemetryExporterAutoConfiguration.class,
                        OpenTelemetryMetricsAutoConfiguration.class, OpenTelemetryMetricsExporterAutoConfiguration.class,
                        MicrometerMetricsOpenTelemetryBridgeAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).hasSingleBean(SimpleMeterRegistry.class);
                    assertThat(context).hasSingleBean(OpenTelemetryMeterRegistry.class);
                });
    }

    /**
     * The Actuator /metrics endpoint reads from the first registry that has the meter, and
     * the registries of the composite one come in no fixed order.
     */
    @Test
    void metersAreOnlyFoundInTheRegistryTheirValuesCanBeReadFrom() {
        contextRunner
                .withConfiguration(AutoConfigurations.of(MetricsAutoConfiguration.class, CompositeMeterRegistryAutoConfiguration.class))
                .run(context -> {
                    CompositeMeterRegistry compositeMeterRegistry = context.getBean(CompositeMeterRegistry.class);
                    assertThat(compositeMeterRegistry.getRegistries()).hasSize(2);

                    compositeMeterRegistry.counter("orders").increment();

                    assertThat(compositeMeterRegistry.getRegistries())
                            .filteredOn(registry -> !registry.find("orders").meters().isEmpty())
                            .singleElement()
                            .isInstanceOf(SimpleMeterRegistry.class);
                    assertThat(context.getBean(SimpleMeterRegistry.class).get("orders").counter().count()).isEqualTo(1);
                });
    }

    @Test
    void meterRegistryConfiguredWithCustomProperties() {
        contextRunner
                .withPropertyValues(
                        "arconia.otel.metrics.micrometer-bridge.base-time-unit=milliseconds",
                        "arconia.otel.metrics.micrometer-bridge.histogram-gauges=false"
                )
                .run(context -> {
                    MeterRegistry registry = context.getBean(SimpleMeterRegistry.class);
                    assertThat(registry).isNotNull();
                    registry = context.getBean(OpenTelemetryMeterRegistry.class);
                    assertThat(registry).isNotNull();

                    OpenTelemetryMeterRegistry otelRegistry = (OpenTelemetryMeterRegistry) registry;

                    Field baseTimeUnitField = ReflectionUtils.findField(OpenTelemetryMeterRegistry.class, "baseTimeUnit");
                    ReflectionUtils.makeAccessible(baseTimeUnitField);
                    assertThat(ReflectionUtils.getField(baseTimeUnitField, otelRegistry)).isEqualTo(TimeUnit.MILLISECONDS);

                    // Field distributionStatisticConfigModifierField = ReflectionUtils.findField(OpenTelemetryMeterRegistry.class, "distributionStatisticConfigModifier");
                    // ReflectionUtils.makeAccessible(distributionStatisticConfigModifierField);
                    // assertThat(ReflectionUtils.getField(distributionStatisticConfigModifierField, otelRegistry)).isEqualTo(DistributionStatisticConfigModifier.DISABLE_HISTOGRAM_GAUGES);

                    Field namingConventionField = ReflectionUtils.findField(OpenTelemetryMeterRegistry.class, "namingConvention");
                    ReflectionUtils.makeAccessible(namingConventionField);
                    assertThat(ReflectionUtils.getField(namingConventionField, otelRegistry)).isEqualTo(NamingConvention.identity);
                });
    }

    @Test
    void meterRegistryAvailableWithMetricsExporters() {
        // OTLP exporter (default)
        contextRunner.run(context -> {
            MeterRegistry registry = context.getBean(SimpleMeterRegistry.class);
            assertThat(registry).isNotNull();
            registry = context.getBean(OpenTelemetryMeterRegistry.class);
            assertThat(registry).isNotNull();
        });

        // OTLP exporter (explicit)
        contextRunner
                .withPropertyValues("arconia.otel.metrics.exporter.type=otlp")
                .run(context -> {
                    MeterRegistry registry = context.getBean(SimpleMeterRegistry.class);
                    assertThat(registry).isNotNull();
                    registry = context.getBean(OpenTelemetryMeterRegistry.class);
                    assertThat(registry).isNotNull();
                });

        // Console exporter
        contextRunner
                .withPropertyValues("arconia.otel.metrics.exporter.type=console")
                .run(context -> {
                    MeterRegistry registry = context.getBean(SimpleMeterRegistry.class);
                    assertThat(registry).isNotNull();
                    registry = context.getBean(OpenTelemetryMeterRegistry.class);
                    assertThat(registry).isNotNull();
                });
    }

}
