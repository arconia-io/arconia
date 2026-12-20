package io.arconia.architecture;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import reactor.core.publisher.Mono;

import io.arconia.dev.ui.server.fixtures.DevUiServerType;
import io.arconia.observation.fixtures.ArconiaOpenTelemetryConvention;
import io.arconia.observation.fixtures.OpenTelemetrySdkConvention;
import io.arconia.testcontainers.fixtures.SpringContainer;

import static io.arconia.architecture.RuleAssertions.assertViolation;

/**
 * Tests for {@link ModuleBoundaryRules}. The fixtures for the rules about the code of some modules
 * live in the packages of those modules.
 */
class ModuleBoundaryRulesTests {

    @Test
    void reactiveTypeIsReported() {
        assertViolation(ModuleBoundaryRules.noReactiveTypes, ReactiveService.class, "reactor.core.publisher.Mono");
    }

    @Test
    void testcontainersModuleUsingSpringIsReported() {
        assertViolation(ModuleBoundaryRules.testcontainersModulesDoNotUseSpring, SpringContainer.class,
                "org.springframework.util.StringUtils");
    }

    @ParameterizedTest
    @ValueSource(classes = { ArconiaOpenTelemetryConvention.class, OpenTelemetrySdkConvention.class })
    void semanticConventionBoundToAnOpenTelemetrySetupIsReported(Class<?> convention) {
        assertViolation(ModuleBoundaryRules.semanticConventionsWorkWithAnyOpenTelemetrySetup, convention,
                convention.getName());
    }

    @Test
    void moduleUsingTheDevUiServerIsReported() {
        assertViolation(ModuleBoundaryRules.devUiServerIsNotUsedByOtherModules, DevUiServerUser.class,
                DevUiServerType.class.getName());
    }

    static class ReactiveService {

        Mono<String> value() {
            return Mono.just("value");
        }

    }

    static class DevUiServerUser {

        DevUiServerType type = new DevUiServerType();

    }

}
