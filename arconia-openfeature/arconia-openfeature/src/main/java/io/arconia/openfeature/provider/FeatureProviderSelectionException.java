package io.arconia.openfeature.provider;

import java.util.List;

/**
 * Thrown when the provider to use cannot be chosen among the available ones.
 */
public class FeatureProviderSelectionException extends RuntimeException {

    private final List<String> availableProviders;

    private final List<String> selectedProviders;

    public FeatureProviderSelectionException(String message, List<String> availableProviders, List<String> selectedProviders) {
        super(message);
        this.availableProviders = List.copyOf(availableProviders);
        this.selectedProviders = List.copyOf(selectedProviders);
    }

    /**
     * Names of the providers available in the application.
     */
    public List<String> getAvailableProviders() {
        return availableProviders;
    }

    /**
     * Names of the providers the configuration selects.
     */
    public List<String> getSelectedProviders() {
        return selectedProviders;
    }

}
