package io.arconia.opentelemetry.autoconfigure.metrics.exporter;

import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

import io.micrometer.core.instrument.util.NamedThreadFactory;
import io.opentelemetry.sdk.metrics.export.CardinalityLimitSelector;
import io.opentelemetry.sdk.metrics.export.MetricExporter;
import io.opentelemetry.sdk.metrics.export.PeriodicMetricReader;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.micrometer.metrics.autoconfigure.export.otlp.OtlpMetricsExportAutoConfiguration;
import org.springframework.boot.thread.Threading;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.core.task.VirtualThreadTaskExecutor;

import io.arconia.opentelemetry.autoconfigure.exporter.OpenTelemetryExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.ConditionalOnOpenTelemetryMetrics;
import io.arconia.opentelemetry.autoconfigure.metrics.OpenTelemetryMeterProviderBuilderCustomizer;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.console.ConsoleMetricsExporterConfiguration;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.otlp.OtlpMetricsExporterConfiguration;

/**
 * Auto-configuration for exporting OpenTelemetry metrics.
 */
@AutoConfiguration(after = OpenTelemetryExporterAutoConfiguration.class,
        before = OtlpMetricsExportAutoConfiguration.class)
@ConditionalOnOpenTelemetryMetrics
@Import({ ConsoleMetricsExporterConfiguration.class, OtlpMetricsExporterConfiguration.class })
@EnableConfigurationProperties(OpenTelemetryMetricsExporterProperties.class)
public final class OpenTelemetryMetricsExporterAutoConfiguration {

    private static final String THREAD_NAME_PREFIX = "otel-metrics";

    @Bean
    OpenTelemetryMeterProviderBuilderCustomizer openTelemetryPeriodicMetricReaders(OpenTelemetryMetricsExporterProperties properties,
                                                                                   CardinalityLimitSelector cardinalityLimitSelector,
                                                                                   ObjectProvider<MetricExporter> metricExporters,
                                                                                   Environment environment
    ) {
        ThreadFactory threadFactory = Threading.VIRTUAL.isActive(environment)
                ? new VirtualThreadTaskExecutor(THREAD_NAME_PREFIX + "-").getVirtualThreadFactory()
                : new NamedThreadFactory(THREAD_NAME_PREFIX);
        return builder -> {
            metricExporters.orderedStream().forEach(metricExporter ->
                    builder.registerMetricReader(PeriodicMetricReader.builder(metricExporter)
                            .setInterval(properties.getInterval())
                            .setExporterTimeout(properties.getExportTimeout())
                            .setExecutor(Executors.newSingleThreadScheduledExecutor(threadFactory))
                            .build(), cardinalityLimitSelector));
        };
    }

}
