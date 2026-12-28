package io.arconia.openfeature.provider.unleash.autoconfigure.devui;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

import io.arconia.core.annotations.Incubating;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.openfeature.autoconfigure.devui.OpenFeatureDevUiModuleCustomizer;
import io.arconia.openfeature.provider.unleash.UnleashFeatureProvider;
import io.arconia.openfeature.provider.unleash.autoconfigure.UnleashFeatureProviderAutoConfiguration;

/**
 * Adds the page that lists the feature flags received from Unleash to the OpenFeature
 * module of the Dev UI.
 */
@AutoConfiguration(after = UnleashFeatureProviderAutoConfiguration.class)
@ConditionalOnClass(DevUiModule.class)
@ConditionalOnBean(UnleashFeatureProvider.class)
@Incubating
public final class UnleashFeatureProviderDevUiAutoConfiguration {

    @Bean
    OpenFeatureDevUiModuleCustomizer unleashFeatureFlagsDevUiCustomizer(UnleashFeatureProvider provider) {
        UnleashFlagsPage flags = new UnleashFlagsPage(provider);
        return module -> module.page(flags.page(), flags::count);
    }

}
