package io.arconia.dev.services.core.registration;

import java.util.stream.Collectors;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.boot.diagnostics.FailureAnalyzer;

/**
 * A {@link FailureAnalyzer} that provides actionable feedback
 * when multiple dev services in the same category are detected.
 */
class MultipleDevServicesFailureAnalyzer extends AbstractFailureAnalyzer<MultipleDevServicesException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, MultipleDevServicesException cause) {
        String properties = cause.getDisablingProperties().values().stream()
                .map(property -> "\t" + property)
                .collect(Collectors.joining(System.lineSeparator()));
        return new FailureAnalysis(
                "Multiple %s dev services detected: %s.".formatted(cause.getCategory(), String.join(", ", cause.getServiceNames())),
                "Keep a single %s dev service: remove the dependency of the others, or disable them with these properties:%n%s"
                        .formatted(cause.getCategory(), properties),
                cause);
    }

}
