package io.arconia.openfeature.gate;

import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.aot.hint.MemberCategory;
import org.springframework.beans.factory.aot.BeanFactoryInitializationAotContribution;
import org.springframework.beans.factory.aot.BeanFactoryInitializationAotProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.expression.ParseException;
import org.springframework.expression.spel.SpelNode;
import org.springframework.expression.spel.ast.BeanReference;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;
import org.springframework.util.StringUtils;

/**
 * Makes the beans that the {@link FeatureGate#attributes() attributes} expressions refer to,
 * as in {@code @regions.current()}, callable in a GraalVM native image, where SpEL calls
 * their methods through reflection.
 * <p>
 * The expressions of the gates of every bean are read when the application is built ahead
 * of time, and each bean they refer to gets its public methods registered for reflection,
 * as Spring Security does for the expressions of its method security annotations.
 */
class FeatureGateBeanReferencesAotProcessor implements BeanFactoryInitializationAotProcessor {

    private final SpelExpressionParser parser = new SpelExpressionParser();

    @Override
    @Nullable
    public BeanFactoryInitializationAotContribution processAheadOfTime(ConfigurableListableBeanFactory beanFactory) {
        Set<Class<?>> referencedTypes = new LinkedHashSet<>();
        for (String beanName : beanFactory.getBeanDefinitionNames()) {
            Class<?> beanType = beanFactory.getType(beanName, false);
            if (beanType == null) {
                continue;
            }
            for (String expression : expressions(ClassUtils.getUserClass(beanType))) {
                for (String referencedBean : beanReferences(expression)) {
                    // A reference to a bean that doesn't exist fails when the expression is evaluated.
                    if (!beanFactory.containsBean(referencedBean)) {
                        continue;
                    }
                    Class<?> referencedType = beanFactory.getType(referencedBean, false);
                    if (referencedType != null) {
                        referencedTypes.add(ClassUtils.getUserClass(referencedType));
                    }
                }
            }
        }
        if (referencedTypes.isEmpty()) {
            return null;
        }
        return (generationContext, code) -> referencedTypes
                .forEach(type -> generationContext.getRuntimeHints().reflection().registerType(type, MemberCategory.INVOKE_PUBLIC_METHODS));
    }

    /**
     * The attributes expressions of the gates of a class, on the class itself and on its
     * methods, found the way the gate finds them, including those that come from an
     * interface or a superclass.
     */
    private static Set<String> expressions(Class<?> type) {
        Set<String> expressions = new LinkedHashSet<>();
        add(expressions, AnnotatedElementUtils.findMergedAnnotation(type, FeatureGate.class));
        for (Method method : ReflectionUtils.getUniqueDeclaredMethods(type, ReflectionUtils.USER_DECLARED_METHODS)) {
            add(expressions, AnnotatedElementUtils.findMergedAnnotation(method, FeatureGate.class));
        }
        return expressions;
    }

    private static void add(Set<String> expressions, @Nullable FeatureGate gate) {
        if (gate != null && StringUtils.hasText(gate.attributes())) {
            expressions.add(gate.attributes());
        }
    }

    /**
     * The names of the beans an expression refers to. An expression that can't be parsed
     * has none here: the gate rejects it when the application starts.
     */
    private Set<String> beanReferences(String expression) {
        Set<String> names = new LinkedHashSet<>();
        try {
            collect(parser.parseRaw(expression).getAST(), names);
        } catch (ParseException ex) {
            // Reported when the application starts.
        }
        return names;
    }

    private static void collect(SpelNode node, Set<String> names) {
        if (node instanceof BeanReference reference) {
            names.add(reference.getName());
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            collect(node.getChild(i), names);
        }
    }

}
