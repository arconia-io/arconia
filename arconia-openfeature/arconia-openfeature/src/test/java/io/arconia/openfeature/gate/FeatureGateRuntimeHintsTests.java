package io.arconia.openfeature.gate;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledInNativeImage;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.aot.hint.predicate.RuntimeHintsPredicates;
import org.springframework.beans.factory.aot.AotServices;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link FeatureGateRuntimeHints}.
 */
@DisabledInNativeImage
class FeatureGateRuntimeHintsTests {

    @Test
    void shouldRegisterRootObjectOfExpressions() {
        RuntimeHints hints = register();
        assertThat(RuntimeHintsPredicates.reflection().onType(FeatureGateExpressionEvaluator.RootObject.class)
                .withMemberCategory(MemberCategory.INVOKE_PUBLIC_METHODS)).accepts(hints);
    }

    @Test
    void shouldRegisterNamesOfMethodAndTargetClass() throws NoSuchMethodException {
        RuntimeHints hints = register();
        assertThat(RuntimeHintsPredicates.reflection().onMethodInvocation(Method.class.getMethod("getName"))).accepts(hints);
        assertThat(RuntimeHintsPredicates.reflection().onMethodInvocation(Class.class.getMethod("getName"))).accepts(hints);
        assertThat(RuntimeHintsPredicates.reflection().onMethodInvocation(Class.class.getMethod("getSimpleName"))).accepts(hints);
    }

    @Test
    void shouldBeRegisteredAsAotService() {
        assertThat(AotServices.factories().load(RuntimeHintsRegistrar.class))
                .anyMatch(FeatureGateRuntimeHints.class::isInstance);
    }

    private RuntimeHints register() {
        RuntimeHints hints = new RuntimeHints();
        new FeatureGateRuntimeHints().registerHints(hints, getClass().getClassLoader());
        return hints;
    }

}
