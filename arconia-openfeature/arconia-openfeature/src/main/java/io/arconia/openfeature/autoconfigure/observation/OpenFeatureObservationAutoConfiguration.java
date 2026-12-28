package io.arconia.openfeature.autoconfigure.observation;

import dev.openfeature.sdk.OpenFeatureAPI;

import io.micrometer.observation.ObservationRegistry;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

import io.arconia.core.annotations.Incubating;
import io.arconia.openfeature.observation.DefaultFeatureFlagEvaluationObservationConvention;
import io.arconia.openfeature.observation.FeatureFlagEvaluationObservationConvention;
import io.arconia.openfeature.observation.ObservationHook;

/**
 * Auto-configuration for the observation of feature flag evaluations.
 */
@AutoConfiguration(afterName = "org.springframework.boot.micrometer.observation.autoconfigure.ObservationAutoConfiguration")
@ConditionalOnClass({ OpenFeatureAPI.class, ObservationRegistry.class })
@ConditionalOnBean(ObservationRegistry.class)
@ConditionalOnBooleanProperty(prefix = OpenFeatureObservationProperties.CONFIG_PREFIX, name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(OpenFeatureObservationProperties.class)
@Incubating
public final class OpenFeatureObservationAutoConfiguration {

    /**
     * The hook has the highest precedence, so that the observation covers what the other
     * hooks do.
     */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @ConditionalOnMissingBean
    ObservationHook openFeatureObservationHook(ObservationRegistry observationRegistry, OpenFeatureObservationProperties properties,
            ObjectProvider<FeatureFlagEvaluationObservationConvention> customConvention) {
        return new ObservationHook(observationRegistry,
                new DefaultFeatureFlagEvaluationObservationConvention(properties.getContextId().isEnabled()),
                customConvention.getIfAvailable());
    }

}
