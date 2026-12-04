package io.arconia.opentelemetry.autoconfigure.exporter.otlp;

import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;

import io.arconia.opentelemetry.autoconfigure.logs.exporter.ConditionalOnOpenTelemetryLoggingExporter;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.ConditionalOnOpenTelemetryMetricsExporter;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.ConditionalOnOpenTelemetryTracingExporter;

/**
 * Determines whether at least one signal is exported via OTLP.
 *
 * @see ConditionalOnOtlpExport
 */
class OnOtlpExportCondition extends AnyNestedCondition {

    OnOtlpExportCondition() {
        super(ConfigurationPhase.PARSE_CONFIGURATION);
    }

    @ConditionalOnOpenTelemetryLoggingExporter("otlp")
    static class LogsExported {}

    @ConditionalOnOpenTelemetryMetricsExporter("otlp")
    static class MetricsExported {}

    @ConditionalOnOpenTelemetryTracingExporter("otlp")
    static class TracesExported {}

}
