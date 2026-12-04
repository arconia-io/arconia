package io.arconia.dev.services.opentelemetry.collector;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.ssl.SslBundle;

import io.arconia.dev.services.core.registration.DiscoveredContainer;

/**
 * Where an OpenTelemetry Collector container discovered from another application receives OTLP data, over
 * HTTPS when the dev service is secured with SSL. It refers to no OpenTelemetry library, so that
 * the connection details factories of each one can use it while the others are missing.
 *
 * @param httpUrl the base URL of the OTLP receiver over HTTP
 * @param grpcUrl the base URL of the OTLP receiver over gRPC
 * @param sslBundle the bundle to connect with over SSL, if SSL is enabled
 */
record OtelCollectorOtlpEndpoints(String httpUrl, String grpcUrl, @Nullable SslBundle sslBundle) {

    static OtelCollectorOtlpEndpoints of(DiscoveredContainer container) {
        String scheme = (container.sslBundle() != null) ? "https" : "http";
        return new OtelCollectorOtlpEndpoints(
                "%s://%s:%d".formatted(scheme, container.host(), container.mappedPort(ArconiaOtelCollectorContainer.OTLP_HTTP_PORT)),
                "%s://%s:%d".formatted(scheme, container.host(), container.mappedPort(ArconiaOtelCollectorContainer.OTLP_GRPC_PORT)),
                container.sslBundle());
    }

}
