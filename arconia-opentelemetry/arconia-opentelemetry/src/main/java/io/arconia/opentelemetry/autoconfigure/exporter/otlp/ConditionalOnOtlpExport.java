package io.arconia.opentelemetry.autoconfigure.exporter.otlp;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.context.annotation.Conditional;

import io.arconia.core.annotations.Internal;

/**
 * Whether the application exports at least one signal (logs, metrics, or traces) via OTLP.
 */
@Internal
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD })
@Documented
@Conditional(OnOtlpExportCondition.class)
public @interface ConditionalOnOtlpExport {

}
