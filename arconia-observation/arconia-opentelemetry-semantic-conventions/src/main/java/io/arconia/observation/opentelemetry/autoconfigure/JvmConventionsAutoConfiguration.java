package io.arconia.observation.opentelemetry.autoconfigure;

import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.micrometer.observation.autoconfigure.condition.ConditionalOnSemanticConventions;
import org.springframework.boot.micrometer.observation.autoconfigure.condition.SemanticConventions;
import org.springframework.context.annotation.Bean;

import io.arconia.observation.opentelemetry.instrumentation.jvm.OpenTelemetryJvmMemoryMeterFilter;

/**
 * Auto-configuration for OpenTelemetry Semantic Conventions for JVM metrics.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/runtime/jvm-metrics/">OpenTelemetry Semantic Conventions for JVM metrics</a>
 */
@AutoConfiguration(afterName = {
        "org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration",
        "org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration"
})
@ConditionalOnSemanticConventions(SemanticConventions.OPEN_TELEMETRY)
@ConditionalOnBean(MeterRegistry.class)
public final class JvmConventionsAutoConfiguration {

    @Bean
    OpenTelemetryJvmMemoryMeterFilter openTelemetryJvmMemoryMeterFilter() {
        return new OpenTelemetryJvmMemoryMeterFilter();
    }

}
