package io.arconia.observation.opentelemetry.ai;

import java.util.EnumSet;
import java.util.Set;

import io.arconia.core.annotations.Incubating;

/**
 * The convention flavor to apply for GenAI observations.
 * <p>
 * Each flavor uses the OpenTelemetry GenAI semantic conventions as a base,
 * overriding only the attributes that differ from the OTel spec.
 */
@Incubating
public enum GenAiConventionFlavor {

    /**
     * OpenTelemetry GenAI semantic conventions.
     *
     * @see <a href="https://opentelemetry.io/docs/specs/semconv/gen-ai/">OTel GenAI Semantic Conventions</a>
     */
    OPENTELEMETRY,

    /**
     * Traceloop OpenLLMetry semantic conventions.
     *
     * @see <a href="https://github.com/traceloop/openllmetry">OpenLLMetry</a>
     */
    OPENLLMETRY,

    /**
     * LangSmith semantic conventions.
     *
     * @see <a href="https://docs.langchain.com/langsmith/trace-with-opentelemetry">LangSmith</a>
     */
    LANGSMITH,

    /**
     * OpenLIT semantic conventions.
     *
     * @see <a href="https://github.com/openlit/openlit">OpenLIT</a>
     */
    OPENLIT,

    /**
     * Langfuse semantic conventions, on top of the OpenTelemetry GenAI semantic conventions.
     *
     * @see <a href="https://langfuse.com/integrations/native/opentelemetry">Langfuse OpenTelemetry</a>
     */
    LANGFUSE;

    /**
     * Returns where the flavor records the captured content unless configured otherwise. The OpenTelemetry flavor
     * doesn't capture content, as the conventions require, while the other flavors follow the instrumentations of
     * their platform, which record it on span attributes.
     */
    public Set<GenAiContentDestination> defaultContentDestinations() {
        return this == OPENTELEMETRY ? Set.of() : Set.of(GenAiContentDestination.SPAN_ATTRIBUTES);
    }

    /**
     * Returns where the flavor can record the captured content. The platforms of the flavors other than
     * OpenTelemetry read the content from span attributes only.
     */
    public Set<GenAiContentDestination> supportedContentDestinations() {
        return this == OPENTELEMETRY ? EnumSet.allOf(GenAiContentDestination.class)
                : Set.of(GenAiContentDestination.SPAN_ATTRIBUTES);
    }

}
