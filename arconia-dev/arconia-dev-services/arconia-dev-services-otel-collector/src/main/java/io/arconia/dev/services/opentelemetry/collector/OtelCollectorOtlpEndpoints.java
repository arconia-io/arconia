package io.arconia.dev.services.opentelemetry.collector;

import io.arconia.dev.services.core.registration.DiscoveredContainer;

/**
 * Where an OpenTelemetry Collector container discovered from another application receives OTLP
 * data. It refers to no OpenTelemetry library, so that the connection details factories of each
 * one can use it while the others are missing.
 *
 * @param httpUrl the base URL of the OTLP receiver over HTTP
 * @param grpcUrl the base URL of the OTLP receiver over gRPC
 */
record OtelCollectorOtlpEndpoints(String httpUrl, String grpcUrl) {

    static OtelCollectorOtlpEndpoints of(DiscoveredContainer container) {
        return new OtelCollectorOtlpEndpoints(
                "http://%s:%d".formatted(container.getHost(), container.getMappedPort(ArconiaOtelCollectorContainer.OTLP_HTTP_PORT)),
                "http://%s:%d".formatted(container.getHost(), container.getMappedPort(ArconiaOtelCollectorContainer.OTLP_GRPC_PORT)));
    }

}
