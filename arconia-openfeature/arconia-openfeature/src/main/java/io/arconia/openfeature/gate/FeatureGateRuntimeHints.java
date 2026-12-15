package io.arconia.openfeature.gate;

import java.lang.reflect.Method;

import org.jspecify.annotations.Nullable;
import org.springframework.aot.hint.ExecutableMode;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.aot.hint.RuntimeHints;
import org.springframework.aot.hint.RuntimeHintsRegistrar;
import org.springframework.util.Assert;
import org.springframework.util.ReflectionUtils;

/**
 * Makes the root object of the {@link FeatureGate#attributes() attributes} expressions
 * readable in a GraalVM native image, where SpEL reads properties through reflection:
 * {@code #root.args} and {@code #root.target}, and the name of the method and of the
 * target class, as in {@code #root.method.name} or {@code #root.targetClass.simpleName}.
 */
class FeatureGateRuntimeHints implements RuntimeHintsRegistrar {

    @Override
    public void registerHints(RuntimeHints hints, @Nullable ClassLoader classLoader) {
        hints.reflection().registerType(FeatureGateExpressionEvaluator.RootObject.class, MemberCategory.INVOKE_PUBLIC_METHODS);
        hints.reflection().registerMethod(method(Method.class, "getName"), ExecutableMode.INVOKE);
        hints.reflection().registerMethod(method(Class.class, "getName"), ExecutableMode.INVOKE);
        hints.reflection().registerMethod(method(Class.class, "getSimpleName"), ExecutableMode.INVOKE);
    }

    private static Method method(Class<?> type, String name) {
        Method method = ReflectionUtils.findMethod(type, name);
        Assert.state(method != null, () -> "%s has no method %s".formatted(type.getName(), name));
        return method;
    }

}
