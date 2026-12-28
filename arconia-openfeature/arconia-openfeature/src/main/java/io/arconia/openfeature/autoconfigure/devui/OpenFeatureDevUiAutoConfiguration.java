package io.arconia.openfeature.autoconfigure.devui;

import dev.openfeature.sdk.OpenFeatureAPI;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.ArconiaDocumentation;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.autoconfigure.OpenFeatureProperties;

/**
 * Contributes the OpenFeature module to the Dev UI.
 */
@AutoConfiguration(after = OpenFeatureAutoConfiguration.class)
@ConditionalOnClass({ DevUiModule.class, OpenFeatureAPI.class })
@ConditionalOnBean(OpenFeatureAPI.class)
@Incubating
public final class OpenFeatureDevUiAutoConfiguration {

    @Bean
    DevUiModule openFeatureDevUiModule(OpenFeatureAPI api, ObjectProvider<OpenFeatureDevUiModuleCustomizer> customizers) {
        OpenFeatureDevUi openFeature = new OpenFeatureDevUi(api);
        DevUiModule.Builder module = DevUiModule.builder()
                .id("openfeature")
                .title("OpenFeature")
                .description("OpenFeature is the open standard for feature flags: the application evaluates flags through one API, and a provider connects it to where the flags are managed.")
                .icon("flag")
                .documentation(ArconiaDocumentation.url("openfeature/"))
                .propertiesPrefix(OpenFeatureProperties.CONFIG_PREFIX)
                .library("OpenFeature Java SDK", OpenFeatureAPI.class)
                .status(openFeature::status)
                .items(openFeature::items);
        customizers.orderedStream().forEach(customizer -> customizer.customize(module));
        return module.build();
    }

}
