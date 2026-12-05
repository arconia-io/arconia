package io.arconia.core.bootstrap.profiles;

import org.jspecify.annotations.Nullable;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;


/**
 * Makes the bootstrap configuration file available in a GraalVM native image.
 */
class BootstrapProfilesRuntimeHints implements RuntimeHintsRegistrar {

    @Override
    public void registerHints(RuntimeHints hints, @Nullable ClassLoader classLoader) {
        hints.resources().registerPattern(BootstrapConfigurationFile.LOCATION);
    }

}
