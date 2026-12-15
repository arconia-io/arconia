package io.arconia.multitenancy.core.autoconfigure;

import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.arconia.multitenancy.core.openfeature.TenantEvaluationContextContributor;
import io.arconia.openfeature.context.EvaluationContextContributor;

/**
 * Configuration for feature flags that depend on the tenant, with Arconia OpenFeature.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass(EvaluationContextContributor.class)
class TenantOpenFeatureConfiguration {

    @Bean
    TenantEvaluationContextContributor tenantEvaluationContextContributor() {
        return new TenantEvaluationContextContributor();
    }

}
