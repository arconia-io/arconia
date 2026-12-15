package io.arconia.openfeature.autoconfigure;

import java.util.List;
import java.util.Map;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.Hook;
import dev.openfeature.sdk.ImmutableContext;
import dev.openfeature.sdk.OpenFeatureAPI;
import dev.openfeature.sdk.Value;
import dev.openfeature.sdk.exceptions.OpenFeatureError;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;
import org.springframework.core.env.Environment;
import org.springframework.http.ProblemDetail;
import org.springframework.util.StringUtils;

import io.arconia.openfeature.OpenFeatureApiCustomizer;
import io.arconia.openfeature.OpenFeatureClientCustomizer;
import io.arconia.openfeature.autoconfigure.OpenFeatureProperties.Startup;
import io.arconia.openfeature.context.ContributorsTransactionContextPropagator;
import io.arconia.openfeature.context.EvaluationContextAttributes;
import io.arconia.openfeature.context.EvaluationContextContributor;
import io.arconia.openfeature.gate.FeatureGateAnnotationBeanPostProcessor;
import io.arconia.openfeature.provider.CompositeFeatureProvider;
import io.arconia.openfeature.provider.FeatureProviderSelector;
import io.arconia.openfeature.web.FeatureNotAvailableExceptionHandler;

/**
 * Auto-configuration for OpenFeature.
 */
@AutoConfiguration
@ConditionalOnClass(OpenFeatureAPI.class)
@EnableConfigurationProperties(OpenFeatureProperties.class)
public final class OpenFeatureAutoConfiguration {

    private static final Logger logger = LoggerFactory.getLogger(OpenFeatureAutoConfiguration.class);

    private static final String APPLICATION_VERSION_PROPERTY = "spring.application.version";

    /**
     * The API of this application context. It is an isolated instance, so that several
     * application contexts in the same JVM never share providers, hooks, or context.
     * <p>
     * The {@link Hook} beans run at every evaluation, in their order: the one with the
     * highest precedence runs around the others.
     */
    @Bean(destroyMethod = "shutdown")
    @ConditionalOnMissingBean
    OpenFeatureAPI openFeatureApi(OpenFeatureProperties properties, Environment environment, ObjectProvider<BuildProperties> buildProperties,
            ObjectProvider<FeatureProvider> providers, ObjectProvider<EvaluationContextContributor> contributors, ObjectProvider<Hook<?>> hooks,
            ObjectProvider<OpenFeatureApiCustomizer> customizers) {
        List<FeatureProvider> selected = FeatureProviderSelector.select(providers.orderedStream().toList(), properties.getProvider());
        OpenFeatureAPI api = OpenFeatureAPI.createIsolated();

        String applicationVersion = applicationVersion(environment, buildProperties.getIfAvailable());
        if (applicationVersion != null) {
            api.setEvaluationContext(new ImmutableContext(Map.of(EvaluationContextAttributes.APPLICATION_VERSION, new Value(applicationVersion))));
        }
        api.setTransactionContextPropagator(new ContributorsTransactionContextPropagator(contributors.orderedStream().toList()));
        // The SDK runs the last hook added around the others: its before stage runs first and its
        // other stages run last. Adding the hooks in reverse order gives that place to the hook
        // with the highest precedence, as with any ordered Spring component that wraps a call.
        hooks.orderedStream().toList().reversed().forEach(api::addHooks);
        customizers.orderedStream().forEach(customizer -> customizer.customize(api));

        if (selected.isEmpty()) {
            logger.warn("No OpenFeature provider is available: flags evaluate to their default values");
        } else if (selected.size() == 1) {
            FeatureProvider provider = selected.getFirst();
            register(api, provider, "provider '%s'".formatted(FeatureProviderSelector.getName(provider)), properties.getStartup());
        } else {
            CompositeFeatureProvider provider = new CompositeFeatureProvider(api, selected);
            register(api, provider, "providers '%s'".formatted(String.join("', '", provider.getProviderNames())), properties.getStartup());
        }
        return api;
    }

    @Bean
    @ConditionalOnMissingBean
    Client openFeatureClient(OpenFeatureAPI api, ObjectProvider<OpenFeatureClientCustomizer> customizers) {
        Client client = api.getClient();
        customizers.orderedStream().forEach(customizer -> customizer.customize(client));
        return client;
    }

    @Bean
    @ConditionalOnMissingBean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static FeatureGateAnnotationBeanPostProcessor featureGateAnnotationBeanPostProcessor(Environment environment, ObjectProvider<Client> client) {
        var processor = new FeatureGateAnnotationBeanPostProcessor(client::getObject);
        // Like the other proxies Spring Boot creates, the gate follows the proxy setting of the application.
        processor.setProxyTargetClass(environment.getProperty("spring.aop.proxy-target-class", Boolean.class, true));
        return processor;
    }

    /**
     * The version of the application, from the configuration or else from the build
     * information, when either is there.
     */
    @Nullable
    private static String applicationVersion(Environment environment, @Nullable BuildProperties buildProperties) {
        String version = environment.getProperty(APPLICATION_VERSION_PROPERTY);
        if (StringUtils.hasText(version)) {
            return version;
        }
        if (buildProperties != null && StringUtils.hasText(buildProperties.getVersion())) {
            return buildProperties.getVersion();
        }
        return null;
    }

    private static void register(OpenFeatureAPI api, FeatureProvider provider, String description, Startup startup) {
        if (startup == Startup.BACKGROUND) {
            api.setProvider(provider);
            logger.info("Registered OpenFeature {}, initializing in the background", description);
            return;
        }
        try {
            api.setProviderAndWait(provider);
            logger.info("Registered OpenFeature {}", description);
        } catch (OpenFeatureError ex) {
            // A chain already says which of its providers failed, and why.
            boolean chain = provider instanceof CompositeFeatureProvider;
            String failure = chain ? ex.getMessage() : "OpenFeature %s failed to initialize: %s".formatted(description, ex.getMessage());
            if (startup == Startup.FAIL_FAST) {
                // The API is not going to be a bean, so nothing else would shut it down.
                api.shutdown();
                throw new IllegalStateException(failure, ex);
            }
            if (chain) {
                logger.error("{}. The other providers keep serving their flags, and the ones that failed catch up when they recover", failure);
            } else {
                logger.error("{}. The flags it serves evaluate to their default values until it recovers", failure);
            }
        }
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnClass(ProblemDetail.class)
    static class FeatureGateWebConfiguration {

        @Bean
        @ConditionalOnMissingBean
        FeatureNotAvailableExceptionHandler featureNotAvailableExceptionHandler() {
            return new FeatureNotAvailableExceptionHandler();
        }

    }

}
