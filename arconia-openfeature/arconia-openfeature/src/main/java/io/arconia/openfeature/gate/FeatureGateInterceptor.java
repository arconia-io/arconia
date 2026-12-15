package io.arconia.openfeature.gate;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.temporal.TemporalAccessor;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.FlagEvaluationDetails;
import dev.openfeature.sdk.ImmutableContext;
import dev.openfeature.sdk.ImmutableStructure;
import dev.openfeature.sdk.Value;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.core.MethodClassKey;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.expression.Expression;
import org.springframework.util.Assert;
import org.springframework.util.ReflectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.util.StringValueResolver;

/**
 * Allow a call to a method guarded by a {@link FeatureGate} through when its flag is on,
 * and rejects it with a {@link FeatureNotAvailableException} otherwise.
 */
final class FeatureGateInterceptor implements MethodInterceptor {

    private static final Logger logger = LoggerFactory.getLogger(FeatureGateInterceptor.class);

    private final Map<MethodClassKey, Gate> gates = new ConcurrentHashMap<>(64);

    // The flags whose evaluation failed, each with the error, that were already reported.
    private final Set<String> reportedFailures = ConcurrentHashMap.newKeySet();

    private final Supplier<Client> client;

    private FeatureGateExpressionEvaluator evaluator = new FeatureGateExpressionEvaluator(null);

    @Nullable
    private StringValueResolver embeddedValueResolver;

    FeatureGateInterceptor(Supplier<Client> client) {
        Assert.notNull(client, "client cannot be null");
        this.client = client;
    }

    void setBeanFactory(BeanFactory beanFactory) {
        evaluator = new FeatureGateExpressionEvaluator(beanFactory);
    }

    void setEmbeddedValueResolver(StringValueResolver embeddedValueResolver) {
        this.embeddedValueResolver = embeddedValueResolver;
    }

    @Override
    @Nullable
    public Object invoke(MethodInvocation invocation) throws Throwable {
        Object target = invocation.getThis();
        Class<?> targetClass = target != null ? AopUtils.getTargetClass(target) : invocation.getMethod().getDeclaringClass();
        if (getGate(invocation.getMethod(), targetClass) instanceof Guarded guarded && !isOpen(guarded, invocation, target, targetClass)) {
            throw new FeatureNotAvailableException(guarded.key());
        }
        return invocation.proceed();
    }

    /**
     * Resolves the gate of every method of the class, so that a gate declared incorrectly
     * is found when the application starts rather than at the first call.
     */
    void validate(Class<?> targetClass) {
        ReflectionUtils.doWithMethods(targetClass, method -> getGate(method, targetClass), ReflectionUtils.USER_DECLARED_METHODS);
    }

    private boolean isOpen(Guarded gate, MethodInvocation invocation, @Nullable Object target, Class<?> targetClass) {
        EvaluationContext context = evaluationContext(gate, invocation, target, targetClass);
        FlagEvaluationDetails<Boolean> details = client.get().getBooleanDetails(gate.key(), gate.defaultValue(), context);
        if (details.getErrorCode() == null) {
            logger.debug("Feature '{}' evaluated to {} (reason: {}, variant: {})", gate.key(), details.getValue(), details.getReason(), details.getVariant());
        } else if (reportedFailures.add(gate.key() + ' ' + details.getErrorCode())) {
            logger.warn("Feature '{}' evaluated to its default value {} because of {}: {}. Further occurrences are logged at debug level",
                    gate.key(), details.getValue(), details.getErrorCode(), details.getErrorMessage());
        } else {
            logger.debug("Feature '{}' evaluated to its default value {} because of {}: {}",
                    gate.key(), details.getValue(), details.getErrorCode(), details.getErrorMessage());
        }
        return Boolean.TRUE.equals(details.getValue());
    }

    /**
     * The attributes the gate adds to the evaluation context of this call, if any.
     */
    private EvaluationContext evaluationContext(Guarded gate, MethodInvocation invocation, @Nullable Object target, Class<?> targetClass) {
        if (gate.attributes() == null) {
            return ImmutableContext.EMPTY;
        }
        Map<String, ?> attributes = evaluator.evaluate(gate.attributes(), gate.method(), invocation.getArguments(), target, targetClass);
        Map<String, Value> values = new LinkedHashMap<>();
        attributes.forEach((name, value) -> {
            if (value != null) {
                try {
                    values.put(name, toValue(value));
                } catch (IllegalArgumentException ex) {
                    throw new IllegalStateException("The attribute '%s' of @FeatureGate on %s %s. Turn it into text or a number in the attributes expression"
                            .formatted(name, gate.method(), ex.getMessage()), ex);
                }
            }
        });
        return values.isEmpty() ? ImmutableContext.EMPTY : new ImmutableContext(values);
    }

    /**
     * Converts the value of an attribute, as {@link FeatureGate#attributes()} describes.
     */
    private static Value toValue(@Nullable Object value) {
        return switch (value) {
            case null -> new Value();
            case Value existing -> existing;
            case String text -> new Value(text);
            case Boolean bool -> new Value(bool);
            case Integer number -> new Value(number);
            case Long number -> new Value(number);
            case Double number -> new Value(number);
            case Float number -> new Value(number.doubleValue());
            case BigDecimal number -> new Value(number.doubleValue());
            case BigInteger number -> number.bitLength() < Long.SIZE ? new Value(number.longValue()) : new Value(number.toString());
            case Number number -> new Value(number.longValue());
            case Instant instant -> new Value(instant);
            case Enum<?> constant -> new Value(constant.name());
            case CharSequence text -> new Value(text.toString());
            case Character character -> new Value(character.toString());
            case UUID id -> new Value(id.toString());
            case TemporalAccessor temporal -> new Value(temporal.toString());
            case Collection<?> elements -> new Value(elements.stream().map(FeatureGateInterceptor::toValue).toList());
            case Map<?, ?> map -> {
                Map<String, Value> structure = new LinkedHashMap<>();
                map.forEach((key, element) -> structure.put(String.valueOf(key), toValue(element)));
                yield new Value(new ImmutableStructure(structure));
            }
            default -> throw new IllegalArgumentException("is a %s, which an evaluation context can't hold".formatted(value.getClass().getName()));
        };
    }

    private Gate getGate(Method method, Class<?> targetClass) {
        return gates.computeIfAbsent(new MethodClassKey(method, targetClass), key -> resolveGate(method, targetClass));
    }

    private Gate resolveGate(Method method, Class<?> targetClass) {
        Method specificMethod = AopUtils.getMostSpecificMethod(method, targetClass);
        if (isObjectMethod(specificMethod)) {
            return Unguarded.INSTANCE;
        }
        FeatureGate methodGate = AnnotatedElementUtils.findMergedAnnotation(specificMethod, FeatureGate.class);
        FeatureGate classGate = AnnotatedElementUtils.findMergedAnnotation(targetClass, FeatureGate.class);
        FeatureGate gate = methodGate != null ? methodGate : classGate;
        if (gate == null) {
            return Unguarded.INSTANCE;
        }

        String key = gate.key();
        if (!StringUtils.hasText(key) && classGate != null) {
            key = classGate.key();
        }
        if (embeddedValueResolver != null) {
            key = embeddedValueResolver.resolveStringValue(key);
        }
        Assert.state(StringUtils.hasText(key), () -> "@FeatureGate on %s does not define the key of a flag".formatted(specificMethod));

        Expression attributes = null;
        if (StringUtils.hasText(gate.attributes())) {
            try {
                attributes = evaluator.parse(gate.attributes());
            } catch (RuntimeException ex) {
                throw new IllegalStateException("The attributes expression '%s' of @FeatureGate on %s is not valid: %s"
                        .formatted(gate.attributes(), specificMethod, ex.getMessage()), ex);
            }
        }
        return new Guarded(key, attributes, gate.defaultValue(), specificMethod);
    }

    /**
     * Whether the method is one of {@link Object}, or overrides {@code toString()}: logging
     * a bean or printing it must never depend on a flag. The proxy answers {@code equals()}
     * and {@code hashCode()} itself, so they never get here.
     */
    private static boolean isObjectMethod(Method method) {
        return method.getDeclaringClass() == Object.class || ReflectionUtils.isToStringMethod(method);
    }

    /**
     * What guards a method: a flag, or nothing.
     */
    private sealed interface Gate permits Guarded, Unguarded {}

    /**
     * A flag guarding a method. The method is the one that carries the annotation, which a
     * call through an interface doesn't name, so that the expression can use the names of
     * its parameters.
     */
    private record Guarded(String key, @Nullable Expression attributes, boolean defaultValue, Method method) implements Gate {}

    private enum Unguarded implements Gate {
        INSTANCE
    }

}
