package io.arconia.opentelemetry.autoconfigure.exporter.otlp;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OnOtlpExportCondition}.
 */
class OnOtlpExportConditionTests {

    private static final String[] NO_SIGNAL_EXPORTED = {
            "arconia.otel.logs.exporter.type=none",
            "arconia.otel.metrics.exporter.type=none",
            "arconia.otel.traces.exporter.type=none"
    };

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(OtlpExportConfiguration.class);

    @Test
    void matchesByDefault() {
        contextRunner.run(context -> assertThat(context).hasBean("otlpExport"));
    }

    @Test
    void matchesWhenOnlyLogsAreExportedViaOtlp() {
        contextRunner
                .withPropertyValues(NO_SIGNAL_EXPORTED)
                .withPropertyValues("arconia.otel.logs.exporter.type=otlp")
                .run(context -> assertThat(context).hasBean("otlpExport"));
    }

    @Test
    void matchesWhenOnlyMetricsAreExportedViaOtlp() {
        contextRunner
                .withPropertyValues(NO_SIGNAL_EXPORTED)
                .withPropertyValues("arconia.otel.metrics.exporter.type=otlp")
                .run(context -> assertThat(context).hasBean("otlpExport"));
    }

    @Test
    void matchesWhenOnlyTracesAreExportedViaOtlp() {
        contextRunner
                .withPropertyValues(NO_SIGNAL_EXPORTED)
                .withPropertyValues("arconia.otel.traces.exporter.type=otlp")
                .run(context -> assertThat(context).hasBean("otlpExport"));
    }

    @Test
    void doesNotMatchWhenNoSignalIsExportedViaOtlp() {
        contextRunner
                .withPropertyValues(
                        "arconia.otel.logs.exporter.type=console",
                        "arconia.otel.metrics.exporter.type=none",
                        "management.tracing.export.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean("otlpExport"));
    }

    @Test
    void doesNotMatchWhenOpenTelemetryIsDisabled() {
        contextRunner
                .withPropertyValues("arconia.otel.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean("otlpExport"));
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnOtlpExport
    static class OtlpExportConfiguration {

        @Bean
        String otlpExport() {
            return "otlpExport";
        }

    }

}
