package io.arconia.openfeature.autoconfigure.actuate;

import dev.openfeature.sdk.OpenFeatureAPI;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.health.autoconfigure.contributor.ConditionalOnEnabledHealthIndicator;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;

import io.arconia.openfeature.actuate.OpenFeatureHealthIndicator;
import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;

/**
 * Auto-configuration for the health of the OpenFeature provider.
 */
@AutoConfiguration(after = OpenFeatureAutoConfiguration.class)
@ConditionalOnClass({ OpenFeatureAPI.class, HealthIndicator.class, ConditionalOnEnabledHealthIndicator.class })
@ConditionalOnBean(OpenFeatureAPI.class)
@ConditionalOnEnabledHealthIndicator("openfeature")
public final class OpenFeatureHealthContributorAutoConfiguration {

    // The name is in lower case so that the health component is called "openfeature",
    // like the property that turns it off.
    @Bean
    @ConditionalOnMissingBean(name = { "openfeatureHealthIndicator", "openfeatureHealthContributor" })
    OpenFeatureHealthIndicator openfeatureHealthIndicator(OpenFeatureAPI api) {
        return new OpenFeatureHealthIndicator(api);
    }

}
