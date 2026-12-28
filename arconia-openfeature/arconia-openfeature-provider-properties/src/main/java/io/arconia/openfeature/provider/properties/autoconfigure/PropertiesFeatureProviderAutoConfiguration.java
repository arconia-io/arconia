package io.arconia.openfeature.provider.properties.autoconfigure;

import java.time.Clock;


import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;

import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.provider.properties.PropertiesFeatureProvider;

/**
 * Auto-configuration for the OpenFeature provider that serves the flags defined in the
 * configuration of the application. The provider is only there when at least one flag is
 * defined, so that the module can sit next to another provider without being selected.
 */
@AutoConfiguration(before = OpenFeatureAutoConfiguration.class)
@Conditional(OnFeatureFlagsConfiguredCondition.class)
@EnableConfigurationProperties(FeatureFlagsProperties.class)
public final class PropertiesFeatureProviderAutoConfiguration {

    // The OpenFeature API shuts the provider down, so Spring doesn't do it a second time.
    @Bean(destroyMethod = "")
    @ConditionalOnMissingBean
    PropertiesFeatureProvider propertiesFeatureProvider(FeatureFlagsProperties properties, ObjectProvider<Clock> clock) {
        return PropertiesFeatureProvider.create(FlagDefinitions.from(properties), clock.getIfUnique(Clock::systemUTC));
    }

}
