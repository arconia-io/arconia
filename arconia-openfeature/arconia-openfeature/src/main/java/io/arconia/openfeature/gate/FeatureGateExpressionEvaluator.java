package io.arconia.openfeature.gate;

import java.lang.reflect.Method;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.context.expression.BeanFactoryResolver;
import org.springframework.context.expression.CachedExpressionEvaluator;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.expression.Expression;

/**
 * Parses the attributes expression of a {@link FeatureGate} and evaluates it against a
 * method call.
 */
final class FeatureGateExpressionEvaluator extends CachedExpressionEvaluator {

    @Nullable
    private final BeanFactoryResolver beanResolver;

    FeatureGateExpressionEvaluator(@Nullable BeanFactory beanFactory) {
        this.beanResolver = beanFactory != null ? new BeanFactoryResolver(beanFactory) : null;
    }

    Expression parse(String expression) {
        return parseExpression(expression);
    }

    Map<String, ?> evaluate(Expression expression, Method method, @Nullable Object[] arguments, @Nullable Object target, Class<?> targetClass) {
        var root = new RootObject(method, arguments, target, targetClass);
        var context = new MethodBasedEvaluationContext(root, method, arguments, getParameterNameDiscoverer());
        if (beanResolver != null) {
            context.setBeanResolver(beanResolver);
        }
        Object result = expression.getValue(context);
        if (result == null) {
            return Map.of();
        }
        if (!(result instanceof Map<?, ?> attributes)) {
            throw new IllegalStateException("The attributes expression '%s' of @FeatureGate on %s must evaluate to a Map<String, ?> but was %s"
                    .formatted(expression.getExpressionString(), method, result.getClass().getName()));
        }
        for (Object key : attributes.keySet()) {
            if (!(key instanceof String)) {
                throw new IllegalStateException("The attributes expression '%s' of @FeatureGate on %s produced a key that is not a String: %s"
                        .formatted(expression.getExpressionString(), method, key));
            }
        }
        @SuppressWarnings("unchecked")
        Map<String, ?> typed = (Map<String, ?>) attributes;
        return typed;
    }

    /**
     * What {@code #root} refers to in an expression.
     */
    record RootObject(Method method, @Nullable Object[] args, @Nullable Object target, Class<?> targetClass) {}

}
