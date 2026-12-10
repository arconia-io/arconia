package io.arconia.opentelemetry.micrometer.metrics.autoconfigure;

import java.time.Duration;

import io.micrometer.core.instrument.Clock;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.CountingMode;
import io.micrometer.core.instrument.simple.SimpleConfig;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.micrometer.v1_5.OpenTelemetryMeterRegistry;
import io.opentelemetry.instrumentation.micrometer.v1_5.OpenTelemetryMeterRegistryBuilder;
import io.opentelemetry.instrumentation.micrometer.v1_5.internal.Internal;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.export.simple.SimpleMetricsExportAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;

import io.arconia.opentelemetry.autoconfigure.OpenTelemetryAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.exporter.OpenTelemetryExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.ConditionalOnOpenTelemetryMetrics;
import io.arconia.opentelemetry.autoconfigure.metrics.OpenTelemetryMetricsAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.ConditionalOnOpenTelemetryMetricsExporter;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.OpenTelemetryMetricsExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.OpenTelemetryMetricsExporterProperties;

/**
 * Auto-configuration for Micrometer metrics bridge to OpenTelemetry.
 */
@AutoConfiguration(
    after = { MetricsAutoConfiguration.class, OpenTelemetryAutoConfiguration.class, OpenTelemetryExporterAutoConfiguration.class,
            OpenTelemetryMetricsAutoConfiguration.class, OpenTelemetryMetricsExporterAutoConfiguration.class },
    before = { CompositeMeterRegistryAutoConfiguration.class, SimpleMetricsExportAutoConfiguration.class }
)
@ConditionalOnProperty(prefix = MicrometerMetricsOpenTelemetryBridgeProperties.CONFIG_PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
// Mutually exclusive with the Micrometer Metrics Registry OTLP.
@ConditionalOnProperty(prefix = "arconia.otel.exporter.otlp.micrometer", name = "enabled", havingValue = "false", matchIfMissing = true)
@ConditionalOnOpenTelemetryMetrics
@Conditional(MicrometerMetricsOpenTelemetryBridgeAutoConfiguration.MetricsExportEnabled.class)
@EnableConfigurationProperties(MicrometerMetricsOpenTelemetryBridgeProperties.class)
public final class MicrometerMetricsOpenTelemetryBridgeAutoConfiguration {

    // A MeterRegistry used exclusively for reading metrics, e.g. from the Actuator /metrics endpoint.
    // This is necessary because the OpenTelemetryMeterRegistry doesn't support reading metrics, but
    // only bridging them to OpenTelemetry.
    @Bean
    SimpleMeterRegistry simpleMeterRegistry(Clock clock, OpenTelemetryMetricsExporterProperties properties) {
        return new SimpleMeterRegistry(new OpenTelemetrySimpleConfig(properties), clock);
    }

    @Bean
    MeterRegistry meterRegistry(MicrometerMetricsOpenTelemetryBridgeProperties properties, Clock clock, OpenTelemetry openTelemetry) {
        OpenTelemetryMeterRegistryBuilder builder = OpenTelemetryMeterRegistry.builder(openTelemetry)
                .setBaseTimeUnit(properties.getBaseTimeUnit())
                .setClock(clock)
                .setMicrometerHistogramGaugesEnabled(properties.isHistogramGauges())
                .setPrometheusMode(false);
        // The meters of this registry have no values to read. Hiding them from the searches
        // makes the readers that take the first registry with a matching meter, such as the
        // Actuator /metrics endpoint, read from the SimpleMeterRegistry, whatever the order
        // of the registries is. OpenTelemetry Instrumentation only offers this in its internal API.
        Internal.setMetersHiddenFromSearch(builder, true);
        return builder.build();
    }

    static class MetricsExportEnabled extends AnyNestedCondition {

        MetricsExportEnabled() {
            super(ConfigurationPhase.REGISTER_BEAN);
        }

        @ConditionalOnOpenTelemetryMetricsExporter("console")
        static class ConsoleMetricsExportEnabled {}

        @ConditionalOnOpenTelemetryMetricsExporter("otlp")
        static class OtlpMetricsExportEnabled {}

    }

    static class OpenTelemetrySimpleConfig implements SimpleConfig {

        private final OpenTelemetryMetricsExporterProperties properties;

        OpenTelemetrySimpleConfig(OpenTelemetryMetricsExporterProperties properties) {
            this.properties = properties;
        }

        @Override
        public String get(String key) {
            return "";
        }

        @Override
        public Duration step() {
            return properties.getInterval();
        }

        @Override
        public CountingMode mode() {
            return CountingMode.CUMULATIVE;
        }

    }

}
