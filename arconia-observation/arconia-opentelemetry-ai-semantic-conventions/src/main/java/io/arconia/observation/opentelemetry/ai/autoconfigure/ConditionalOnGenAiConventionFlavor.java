package io.arconia.observation.opentelemetry.ai.autoconfigure;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.context.annotation.Conditional;

import io.arconia.observation.opentelemetry.ai.GenAiConventionFlavor;

/**
 * Matches when the configured flavor of the OpenTelemetry Semantic Conventions for Generative AI is the given one,
 * bound as {@link OpenTelemetryAiConventionsProperties} binds it, so that the flavor configurations and the properties
 * always agree, also for values written differently, such as {@code open-lit}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Conditional(OnGenAiConventionFlavorCondition.class)
@interface ConditionalOnGenAiConventionFlavor {

    /**
     * The flavor that must be configured.
     */
    GenAiConventionFlavor value();

}
