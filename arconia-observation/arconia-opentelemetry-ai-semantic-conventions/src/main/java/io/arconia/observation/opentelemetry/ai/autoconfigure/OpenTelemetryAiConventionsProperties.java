package io.arconia.observation.opentelemetry.ai.autoconfigure;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.ai.GenAiContentDestination;
import io.arconia.observation.opentelemetry.ai.GenAiConventionFlavor;

/**
 * Configuration properties for the OpenTelemetry AI Semantic Conventions.
 */
@Incubating
@ConfigurationProperties(prefix = OpenTelemetryAiConventionsProperties.CONFIG_PREFIX)
public class OpenTelemetryAiConventionsProperties implements InitializingBean {

    public static final String CONFIG_PREFIX = "arconia.observations.conventions.opentelemetry.ai";

    /**
     * Whether to enable the OpenTelemetry AI Semantic Conventions module.
     */
    private boolean enabled = true;

    /**
     * The convention flavor to apply. Accepted values: opentelemetry, openlit, openllmetry, langsmith, langfuse.
     */
    private GenAiConventionFlavor flavor = GenAiConventionFlavor.OPENTELEMETRY;

    /**
     * Where to record the content of model calls and tool executions, such as messages, tool definitions, and tool
     * arguments and results. An empty value turns capturing off. The default depends on the flavor: the
     * opentelemetry flavor doesn't capture content, the other flavors record it on span attributes. Accepted values:
     * span-attributes, span-events, log-events. The flavors other than opentelemetry support span-attributes only.
     */
    @Nullable
    private Set<GenAiContentDestination> captureContent;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public GenAiConventionFlavor getFlavor() {
        return flavor;
    }

    public void setFlavor(GenAiConventionFlavor flavor) {
        this.flavor = flavor;
    }

    public @Nullable Set<GenAiContentDestination> getCaptureContent() {
        return captureContent;
    }

    public void setCaptureContent(@Nullable Set<GenAiContentDestination> captureContent) {
        this.captureContent = captureContent;
    }

    @Override
    public void afterPropertiesSet() {
        validateCaptureContent();
    }

    private void validateCaptureContent() {
        if (captureContent == null) {
            return;
        }
        Set<GenAiContentDestination> unsupported = EnumSet.noneOf(GenAiContentDestination.class);
        unsupported.addAll(captureContent);
        unsupported.removeAll(flavor.supportedContentDestinations());
        if (!unsupported.isEmpty()) {
            throw new InvalidConfigurationPropertyValueException(CONFIG_PREFIX + ".capture-content", toPropertyValues(captureContent),
                    "The %s flavor supports only these destinations: %s".formatted(toPropertyValue(flavor),
                            toPropertyValues(flavor.supportedContentDestinations())));
        }
    }

    private static String toPropertyValues(Collection<? extends Enum<?>> values) {
        return values.stream()
                .sorted()
                .map(OpenTelemetryAiConventionsProperties::toPropertyValue)
                .collect(Collectors.joining(", "));
    }

    private static String toPropertyValue(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    // The methods below resolve the effective settings. They aren't getters, so that they aren't bound as properties.

    /**
     * Returns where the captured content is recorded: the configured destinations, or the default ones of the flavor.
     * The content isn't captured when it's empty.
     */
    public Set<GenAiContentDestination> contentDestinations() {
        return captureContent != null ? captureContent : flavor.defaultContentDestinations();
    }

    /**
     * Whether the captured content is recorded in the given destination.
     */
    public boolean capturesContentIn(GenAiContentDestination destination) {
        return contentDestinations().contains(destination);
    }

}
