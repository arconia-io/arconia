package io.arconia.dev.services.core.registration;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks the container bean of a dev service, to tell it apart from the containers an
 * application declares itself.
 *
 * @see DevServiceContainerConnectionDetailsFactory
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.FIELD })
@Documented
@interface DevServiceContainer {
}
