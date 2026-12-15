package io.arconia.openfeature.autoconfigure;

import java.util.HashSet;
import java.util.List;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

import io.arconia.openfeature.provider.FeatureProviderSelectionException;

/**
 * A {@link org.springframework.boot.diagnostics.FailureAnalyzer} that explains how to choose
 * the OpenFeature provider when the application cannot choose it on its own.
 */
class FeatureProviderSelectionFailureAnalyzer extends AbstractFailureAnalyzer<FeatureProviderSelectionException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, FeatureProviderSelectionException cause) {
        return new FailureAnalysis(
                """
                %s.
                Available providers: %s
                Selected providers: %s""".formatted(cause.getMessage(), describe(cause.getAvailableProviders()), describe(cause.getSelectedProviders())),
                action(cause),
                cause);
    }

    private static String action(FeatureProviderSelectionException cause) {
        List<String> available = cause.getAvailableProviders();
        if (new HashSet<>(available).size() < available.size()) {
            return "Give each provider its own name, which comes from its metadata, or remove one of the providers that share a name.";
        }
        return """
                Set '%s.provider' to the name of the provider to use, or to a comma-separated list \
                of names to chain several providers in that order.""".formatted(OpenFeatureProperties.CONFIG_PREFIX);
    }

    private static String describe(List<String> names) {
        return names.isEmpty() ? "none" : String.join(", ", names);
    }

}
