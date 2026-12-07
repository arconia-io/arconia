package io.arconia.core.bootstrap.profiles;

import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledInNativeImage;
import org.springframework.aot.hint.ResourcePatternHint;
import org.springframework.aot.hint.ResourcePatternHints;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.beans.factory.aot.AotServices;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link BootstrapProfilesRuntimeHints}.
 */
@DisabledInNativeImage
class BootstrapProfilesRuntimeHintsTests {

    @Test
    void shouldRegisterResources() {
        RuntimeHints hints = register();
        assertThat(hints.resources().resourcePatternHints()).hasSize(1)
                .anySatisfy(include(BootstrapConfigurationFile.LOCATION));
    }

    @Test
    void shouldBeRegisteredAsAotService() {
        assertThat(AotServices.factories().load(RuntimeHintsRegistrar.class))
                .anyMatch(BootstrapProfilesRuntimeHints.class::isInstance);
    }

    private RuntimeHints register() {
        RuntimeHints hints = new RuntimeHints();
        new BootstrapProfilesRuntimeHints().registerHints(hints, getClass().getClassLoader());
        return hints;
    }

    private Consumer<ResourcePatternHints> include(String... patterns) {
        return (hint) -> assertThat(hint.getIncludes()).map(ResourcePatternHint::getPattern).contains(patterns);
    }

}
