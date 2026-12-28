package io.arconia.openfeature.autoconfigure.devui;

import io.arconia.core.annotations.Incubating;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Callback for adding to the OpenFeature module of the Dev UI, for example a page that
 * lists the feature flags of a provider. The customizers defined as beans are applied in
 * order before the module is built.
 */
@FunctionalInterface
@Incubating
public interface OpenFeatureDevUiModuleCustomizer {

    void customize(DevUiModule.Builder module);

}
