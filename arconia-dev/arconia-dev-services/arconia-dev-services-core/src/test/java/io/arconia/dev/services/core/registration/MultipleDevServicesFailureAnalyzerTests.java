package io.arconia.dev.services.core.registration;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.diagnostics.FailureAnalysis;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link MultipleDevServicesFailureAnalyzer}.
 */
class MultipleDevServicesFailureAnalyzerTests {

    private final MultipleDevServicesFailureAnalyzer analyzer = new MultipleDevServicesFailureAnalyzer();

    @Test
    void shouldProduceActionableFailureAnalysis() {
        var exception = new MultipleDevServicesException("opentelemetry", Map.of(
                "openlit", "arconia.dev.services.openlit.enabled=false",
                "lgtm", "arconia.dev.services.lgtm.enabled=false"));

        FailureAnalysis analysis = analyzer.analyze(exception, exception);

        assertThat(analysis).isNotNull();
        assertThat(analysis.getDescription()).isEqualTo("Multiple opentelemetry dev services detected: lgtm, openlit.");
        assertThat(analysis.getAction()).isEqualTo("""
                Keep a single opentelemetry dev service: remove the dependency of the others, or disable them with these properties:
                	arconia.dev.services.lgtm.enabled=false
                	arconia.dev.services.openlit.enabled=false""".replace("\n", System.lineSeparator()));
    }

}
