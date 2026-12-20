package io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp;

import io.arconia.opentelemetry.autoconfigure.exporter.otlp.OtlpConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;

/**
 * Connection details to establish a connection to an OTLP endpoint for tracing.
 */
public interface OtlpTracingConnectionDetails extends OtlpConnectionDetails {

    String TRACES_PATH = "/v1/traces";

    String getTracesUrl(Protocol protocol);

}
