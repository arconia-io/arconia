package io.arconia.openfeature.gate;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.core.annotation.AliasFor;

/**
 * Guards a method, or every method of a class, behind a boolean feature flag. When the
 * flag is on, the method runs. When it is off, a {@link FeatureNotAvailableException} is
 * thrown instead, and a web application answers as if the feature didn't exist.
 * <p>
 * An annotation on a method takes precedence over one on its class. A method-level
 * annotation without a key uses the key of the class-level one, and its own values for
 * everything else. The methods of {@link Object} are never guarded, and neither is
 * {@code toString()} when the class overrides it.
 * <p>
 * On a class, the annotation guards every method called through the bean, including those that the
 * framework calls, such as {@code @EventListener} and {@code @Scheduled} methods or
 * {@code SmartLifecycle} callbacks. While the flag is off, they fail too: a listener of
 * the events of the application context makes the startup fail. On such a class, guard the
 * methods one by one instead.
 * <p>
 * The annotation works on Spring beans, through a proxy, so it has no effect on a method
 * the bean calls on itself.
 */
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface FeatureGate {

    /**
     * Alias for {@link #key}.
     */
    @AliasFor("key")
    String value() default "";

    /**
     * Key of the flag. It can contain {@code ${...}} placeholders, which are resolved
     * against the configuration of the application.
     */
    @AliasFor("value")
    String key() default "";

    /**
     * SpEL expression that evaluates to a {@code Map<String, ?>} of attributes to add to
     * the evaluation context of the call. The expression can use the method arguments by
     * name ({@code #isbn}) or by position ({@code #a0}), beans ({@code @beanName}), and the
     * call itself ({@code #root.method}, {@code #root.args}, {@code #root.target},
     * {@code #root.targetClass}). For example: {@code "{isbn: #isbn}"}.
     * <p>
     * The values can be text, booleans, numbers, instants, or lists and maps of them.
     * Enums become their name, and identifiers and other dates and times become their
     * text. Any other type makes the call fail.
     */
    String attributes() default "";

    /**
     * Value to assume when the flag cannot be evaluated, for example when the provider
     * doesn't know it or is not available. By default, the feature is then off.
     */
    boolean defaultValue() default false;

}
