package io.arconia.openfeature;

import dev.openfeature.sdk.OpenFeatureAPI;

/**
 * Callback for customizing the auto-configured {@link OpenFeatureAPI}, for example to add
 * event handlers. It runs before the provider is registered.
 */
@FunctionalInterface
public interface OpenFeatureApiCustomizer {

    void customize(OpenFeatureAPI api);

}
