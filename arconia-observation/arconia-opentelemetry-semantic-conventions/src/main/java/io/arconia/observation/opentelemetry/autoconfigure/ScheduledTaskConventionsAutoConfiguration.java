package io.arconia.observation.opentelemetry.autoconfigure;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.micrometer.observation.autoconfigure.condition.ConditionalOnSemanticConventions;
import org.springframework.boot.micrometer.observation.autoconfigure.condition.SemanticConventions;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.support.ScheduledTaskObservationContext;

import io.arconia.observation.opentelemetry.scheduling.OpenTelemetryScheduledTaskObservationConvention;

/**
 * Auto-configuration for OpenTelemetry Semantic Conventions for scheduled tasks.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/registry/attributes/code/">OpenTelemetry Semantic Conventions for code attributes</a>
 */
@AutoConfiguration
@ConditionalOnClass(ScheduledTaskObservationContext.class)
@ConditionalOnSemanticConventions(SemanticConventions.OPEN_TELEMETRY)
public final class ScheduledTaskConventionsAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    OpenTelemetryScheduledTaskObservationConvention openTelemetryScheduledTaskObservationConvention() {
        return new OpenTelemetryScheduledTaskObservationConvention();
    }

}
