package io.arconia.observation.opentelemetry.ai;

import io.arconia.core.annotations.Incubating;

/**
 * Where to record the captured content of model calls and tool executions.
 */
@Incubating
public enum GenAiContentDestination {

    /**
     * Record the content as attributes of the model call and tool execution spans.
     */
    SPAN_ATTRIBUTES,

    /**
     * Record the content of model calls in a {@code gen_ai.client.inference.operation.details} event
     * attached to the model call span.
     */
    SPAN_EVENTS,

    /**
     * Record the content of model calls in a {@code gen_ai.client.inference.operation.details} event
     * exported through the OpenTelemetry Logs API and correlated with the model call span.
     */
    LOG_EVENTS

}
