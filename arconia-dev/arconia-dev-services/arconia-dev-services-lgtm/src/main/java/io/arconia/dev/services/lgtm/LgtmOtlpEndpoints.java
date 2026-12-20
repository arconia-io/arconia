package io.arconia.dev.services.lgtm;

import io.arconia.dev.services.core.registration.DiscoveredContainer;

/**
 * Where a Grafana LGTM container discovered from another application receives OTLP data. It
 * refers to no OpenTelemetry library, so that the connection details factories of each one can
 * use it while the others are missing.
 *
 * @param httpUrl the base URL of the OTLP receiver over HTTP
 * @param grpcUrl the base URL of the OTLP receiver over gRPC
 */
record LgtmOtlpEndpoints(String httpUrl, String grpcUrl) {

    static LgtmOtlpEndpoints of(DiscoveredContainer container) {
        return new LgtmOtlpEndpoints(
                "http://%s:%d".formatted(container.getHost(), container.getMappedPort(LgtmDevServicesAutoConfiguration.OTLP_HTTP_PORT)),
                "http://%s:%d".formatted(container.getHost(), container.getMappedPort(LgtmDevServicesAutoConfiguration.OTLP_GRPC_PORT)));
    }

}
