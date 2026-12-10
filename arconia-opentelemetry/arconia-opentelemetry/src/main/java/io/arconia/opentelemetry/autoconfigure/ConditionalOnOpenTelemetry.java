package io.arconia.opentelemetry.autoconfigure;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;

/**
 * Whether OpenTelemetry support is eligible for registration, which is the case unless it is disabled.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD })
@Documented
@ConditionalOnBooleanProperty(name = OpenTelemetryProperties.CONFIG_PREFIX + ".enabled", matchIfMissing = true)
public @interface ConditionalOnOpenTelemetry {

}
