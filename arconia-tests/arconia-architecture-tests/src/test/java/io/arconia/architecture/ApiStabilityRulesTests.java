package io.arconia.architecture;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static io.arconia.architecture.RuleAssertions.assertNoViolation;
import static io.arconia.architecture.RuleAssertions.assertViolation;

/**
 * Tests for {@link ApiStabilityRules}.
 */
class ApiStabilityRulesTests {

    @Test
    void methodExposingInternalTypeIsReported() {
        assertViolation(ApiStabilityRules.apiDoesNotExposeInternalTypes, ApiStabilityFixtures.ExposedReturnType.class,
                "exposes the internal type");
    }

    @Test
    void methodExposingTypeNestedInInternalTypeIsReported() {
        assertViolation(ApiStabilityRules.apiDoesNotExposeInternalTypes, ApiStabilityFixtures.ExposedNestedType.class,
                "exposes the internal type");
    }

    @Test
    void internalParentIsReported() {
        assertViolation(ApiStabilityRules.apiDoesNotExposeInternalTypes, ApiStabilityFixtures.InternalParent.class,
                "has the internal parent");
    }

    @ParameterizedTest
    @ValueSource(classes = { ApiStabilityFixtures.InternalMethod.class, ApiStabilityFixtures.InternalType.class,
            ApiStabilityFixtures.NonPublicType.class })
    void codeOutsideTheApiIsIgnored(Class<?> type) {
        assertNoViolation(ApiStabilityRules.apiDoesNotExposeInternalTypes.allowEmptyShould(true), type);
    }

    @Test
    void incubatingTypeInIncubatingModuleIsReported() {
        assertViolation(ApiStabilityRules.incubatingModulesHaveNoIncubatingTypes, ApiStabilityFixtures.IncubatingType.class,
                "IncubatingType");
    }

    @Test
    void incubatingMethodInIncubatingModuleIsReported() {
        assertViolation(ApiStabilityRules.incubatingModulesHaveNoIncubatingMethods,
                ApiStabilityFixtures.IncubatingMethod.class, "incubating()");
    }

}
