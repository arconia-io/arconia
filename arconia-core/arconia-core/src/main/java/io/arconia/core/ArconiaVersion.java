package io.arconia.core;

import org.jspecify.annotations.Nullable;

/**
 * The version of Arconia the application runs on.
 */
public final class ArconiaVersion {

    private ArconiaVersion() {}

    /**
     * The version of Arconia, such as {@code 1.0.0}, or {@code null} when it can't be
     * determined, as when the Arconia classes aren't loaded from a JAR.
     */
    public static @Nullable String getVersion() {
        Package arconiaPackage = ArconiaVersion.class.getPackage();
        return (arconiaPackage != null) ? arconiaPackage.getImplementationVersion() : null;
    }

}
