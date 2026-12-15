package io.arconia.openfeature.autoconfigure;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.diagnostics.FailureAnalysis;

import io.arconia.openfeature.provider.FeatureProviderSelectionException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link FeatureProviderSelectionFailureAnalyzer}.
 */
class FeatureProviderSelectionFailureAnalyzerTests {

    private final FeatureProviderSelectionFailureAnalyzer analyzer = new FeatureProviderSelectionFailureAnalyzer();

    @Test
    void whenSeveralProvidersAvailableThenAnalysisNamesThemAndTheProperty() {
        var exception = new FeatureProviderSelectionException("Several OpenFeature providers are available and none is selected",
                List.of("properties", "unleash"), List.of());

        FailureAnalysis analysis = analyzer.analyze(new IllegalStateException(exception));

        assertThat(analysis).isNotNull();
        assertThat(analysis.getDescription()).isEqualTo("""
                Several OpenFeature providers are available and none is selected.
                Available providers: properties, unleash
                Selected providers: none""");
        assertThat(analysis.getAction()).contains("'arconia.openfeature.provider'");
        assertThat(analysis.getCause()).isSameAs(exception);
    }

    @Test
    void whenProvidersShareANameThenAnalysisAsksForDistinctNames() {
        var exception = new FeatureProviderSelectionException("Several OpenFeature providers are named 'unleash'",
                List.of("unleash", "unleash"), List.of("unleash"));

        FailureAnalysis analysis = analyzer.analyze(exception);

        assertThat(analysis).isNotNull();
        assertThat(analysis.getDescription()).startsWith("Several OpenFeature providers are named 'unleash'.");
        assertThat(analysis.getAction()).startsWith("Give each provider its own name").doesNotContain("arconia.openfeature.provider");
    }

}
