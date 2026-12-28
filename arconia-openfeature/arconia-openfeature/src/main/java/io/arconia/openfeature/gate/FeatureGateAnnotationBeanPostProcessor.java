package io.arconia.openfeature.gate;

import java.util.function.Supplier;

import dev.openfeature.sdk.Client;

import org.springframework.aop.framework.autoproxy.AbstractBeanFactoryAwareAdvisingPostProcessor;
import org.springframework.aop.support.AopUtils;
import org.springframework.aop.support.ComposablePointcut;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.context.EmbeddedValueResolverAware;
import org.springframework.util.StringValueResolver;
import org.springframework.util.function.SingletonSupplier;

import io.arconia.core.annotations.Internal;

/**
 * Applies {@link FeatureGate} to the beans that declare it, on their class or on one of
 * their methods. A gate declared incorrectly fails the startup of the application.
 * <p>
 * The gate runs before any other advice of the bean, so a feature that is off doesn't
 * start a transaction or run anything else on its way.
 */
@Internal
public class FeatureGateAnnotationBeanPostProcessor extends AbstractBeanFactoryAwareAdvisingPostProcessor implements EmbeddedValueResolverAware {

    private final FeatureGateInterceptor interceptor;

    /**
     * The client that evaluates the flags is asked for at the first guarded call, so that it
     * is not created before the beans it may depend on.
     */
    public FeatureGateAnnotationBeanPostProcessor(Supplier<Client> client) {
        this.interceptor = new FeatureGateInterceptor(SingletonSupplier.of(client));
        setBeforeExistingAdvisors(true);
        var pointcut = new ComposablePointcut(new AnnotationMatchingPointcut(FeatureGate.class, true))
                .union(new AnnotationMatchingPointcut(null, FeatureGate.class, true));
        this.advisor = new DefaultPointcutAdvisor(pointcut, interceptor);
    }

    @Override
    public void setBeanFactory(BeanFactory beanFactory) {
        super.setBeanFactory(beanFactory);
        interceptor.setBeanFactory(beanFactory);
    }

    @Override
    public void setEmbeddedValueResolver(StringValueResolver resolver) {
        interceptor.setEmbeddedValueResolver(resolver);
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        // The class behind the bean is the one to look at, as the bean may already be a proxy.
        Class<?> targetClass = AopUtils.getTargetClass(bean);
        if (isEligible(targetClass)) {
            interceptor.validate(targetClass);
        }
        return super.postProcessAfterInitialization(bean, beanName);
    }

}
