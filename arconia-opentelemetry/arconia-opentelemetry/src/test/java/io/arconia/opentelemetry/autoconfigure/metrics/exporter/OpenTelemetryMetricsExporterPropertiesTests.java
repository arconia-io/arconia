package io.arconia.opentelemetry.autoconfigure.metrics.exporter;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import io.arconia.opentelemetry.autoconfigure.exporter.ExporterType;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.OtlpExporterConfig;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryMetricsExporterProperties}.
 */
class OpenTelemetryMetricsExporterPropertiesTests {

    @Test
    void shouldHaveCorrectConfigPrefix() {
        assertThat(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX).isEqualTo("arconia.otel.metrics.exporter");
    }

    @Test
    void shouldCreateInstanceWithDefaultValues() {
        OpenTelemetryMetricsExporterProperties properties = new OpenTelemetryMetricsExporterProperties();

        assertThat(properties.getType()).isNull();
        assertThat(properties.getInterval()).isEqualTo(Duration.ofSeconds(60));
        assertThat(properties.getExportTimeout()).isEqualTo(Duration.ofSeconds(30));
        assertThat(properties.getAggregationTemporality()).isEqualTo(AggregationTemporalityStrategy.CUMULATIVE);
        assertThat(properties.getHistogramAggregation()).isEqualTo(HistogramAggregationStrategy.EXPLICIT_BUCKET_HISTOGRAM);
        assertThat(properties.getOtlp()).isNotNull().isInstanceOf(OtlpExporterConfig.class);
    }

    @Test
    void shouldUpdateValuese() {
        OpenTelemetryMetricsExporterProperties properties = new OpenTelemetryMetricsExporterProperties();

        properties.setType(ExporterType.NONE);
        properties.setInterval(Duration.ofSeconds(10));
        properties.setExportTimeout(Duration.ofSeconds(5));
        properties.setAggregationTemporality(AggregationTemporalityStrategy.DELTA);
        properties.setHistogramAggregation(HistogramAggregationStrategy.BASE2_EXPONENTIAL_BUCKET_HISTOGRAM);

        assertThat(properties.getType()).isEqualTo(ExporterType.NONE);
        assertThat(properties.getInterval()).isEqualTo(Duration.ofSeconds(10));
        assertThat(properties.getExportTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.getAggregationTemporality()).isEqualTo(AggregationTemporalityStrategy.DELTA);
        assertThat(properties.getHistogramAggregation()).isEqualTo(HistogramAggregationStrategy.BASE2_EXPONENTIAL_BUCKET_HISTOGRAM);
    }

}
