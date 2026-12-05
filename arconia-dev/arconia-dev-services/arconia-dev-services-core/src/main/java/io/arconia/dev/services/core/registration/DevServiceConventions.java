package io.arconia.dev.services.core.registration;

import org.jspecify.annotations.Nullable;

import io.arconia.core.ArconiaDocumentation;

/**
 * Common conventions for resolving metadata about Dev Services, such as where their
 * documentation is published.
 */
final class DevServiceConventions {

    private static final String ARCONIA_PACKAGE = "io.arconia.dev.services.";

    private DevServiceConventions() {}

    /**
     * The page about the dev service with the given name in the documentation of Arconia, when
     * it is one of the dev services of Arconia.
     */
    static @Nullable String documentation(@Nullable Class<?> registrarType, String name) {
        // Each dev service has a page named after it.
        return isArconia(registrarType) ? ArconiaDocumentation.url("dev-services/" + name + "/") : null;
    }

    private static boolean isArconia(@Nullable Class<?> registrarType) {
        return registrarType != null && registrarType.getPackageName().startsWith(ARCONIA_PACKAGE);
    }

}
