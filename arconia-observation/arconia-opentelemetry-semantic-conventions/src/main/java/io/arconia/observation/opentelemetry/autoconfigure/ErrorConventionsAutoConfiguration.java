package io.arconia.observation.opentelemetry.autoconfigure;

import io.micrometer.observation.ObservationFilter;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.micrometer.observation.autoconfigure.condition.ConditionalOnSemanticConventions;
import org.springframework.boot.micrometer.observation.autoconfigure.condition.SemanticConventions;
import org.springframework.context.annotation.Bean;

import io.arconia.observation.opentelemetry.instrumentation.error.OpenTelemetryErrorTypeObservationFilter;

/**
 * Auto-configuration for OpenTelemetry Semantic Conventions for errors.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/registry/attributes/error/">OpenTelemetry Semantic Conventions for Errors</a>
 */
@AutoConfiguration
@ConditionalOnClass(ObservationFilter.class)
@ConditionalOnSemanticConventions(SemanticConventions.OPEN_TELEMETRY)
public final class ErrorConventionsAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(OpenTelemetryErrorTypeObservationFilter.class)
    OpenTelemetryErrorTypeObservationFilter openTelemetryErrorTypeObservationFilter() {
        return new OpenTelemetryErrorTypeObservationFilter();
    }

}
