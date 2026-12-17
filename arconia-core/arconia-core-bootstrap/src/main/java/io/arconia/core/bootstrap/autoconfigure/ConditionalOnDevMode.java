package io.arconia.core.bootstrap.autoconfigure;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.context.annotation.Conditional;

/**
 * {@link Conditional @Conditional} that only matches when the application is running in dev mode.
 * <p>
 * During Spring AOT processing, the application runs in prod mode unless the bootstrap mode is
 * set explicitly, so the beans guarded by this condition are left out of the AOT artifacts.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD })
@Documented
@Conditional(OnDevModeCondition.class)
public @interface ConditionalOnDevMode {}
