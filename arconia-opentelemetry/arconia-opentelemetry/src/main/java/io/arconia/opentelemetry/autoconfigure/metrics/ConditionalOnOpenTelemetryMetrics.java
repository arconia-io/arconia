package io.arconia.opentelemetry.autoconfigure.metrics;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;

import io.arconia.opentelemetry.autoconfigure.ConditionalOnOpenTelemetry;

/**
 * Whether OpenTelemetry metrics support is eligible for registration.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD })
@Documented
@ConditionalOnOpenTelemetry
@ConditionalOnBooleanProperty(name = OpenTelemetryMetricsProperties.CONFIG_PREFIX + ".enabled", matchIfMissing = true)
public @interface ConditionalOnOpenTelemetryMetrics {

}
