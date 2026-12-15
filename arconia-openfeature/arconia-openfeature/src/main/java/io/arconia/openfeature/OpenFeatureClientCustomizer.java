package io.arconia.openfeature;

import dev.openfeature.sdk.Client;

/**
 * Callback for customizing the auto-configured {@link Client}, for example to add hooks
 * or an evaluation context that only apply to it.
 */
@FunctionalInterface
public interface OpenFeatureClientCustomizer {

    void customize(Client client);

}
