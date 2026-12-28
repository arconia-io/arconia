package io.arconia.openfeature.provider.properties.autoconfigure.devui;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

import io.arconia.core.annotations.Incubating;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.openfeature.autoconfigure.devui.OpenFeatureDevUiModuleCustomizer;
import io.arconia.openfeature.provider.properties.PropertiesFeatureProvider;
import io.arconia.openfeature.provider.properties.autoconfigure.PropertiesFeatureProviderAutoConfiguration;

/**
 * Adds the page that lists the feature flags defined in the configuration to the
 * OpenFeature module of the Dev UI.
 */
@AutoConfiguration(after = PropertiesFeatureProviderAutoConfiguration.class)
@ConditionalOnClass(DevUiModule.class)
@ConditionalOnBean(PropertiesFeatureProvider.class)
@Incubating
public final class PropertiesFeatureProviderDevUiAutoConfiguration {

    @Bean
    OpenFeatureDevUiModuleCustomizer propertiesFeatureFlagsDevUiCustomizer(PropertiesFeatureProvider provider) {
        FeatureFlagsPage flags = new FeatureFlagsPage(provider);
        return module -> module.page(flags.page(), flags::count);
    }

}
