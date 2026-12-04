package io.arconia.dev.services.openlit;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.OtlpConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.otlp.OtlpLoggingConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.otlp.OtlpMetricsConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp.OtlpTracingConnectionDetails;
import io.arconia.testcontainers.openlit.OpenLitContainer;

/**
 * Base class for the factories providing the {@link OtlpConnectionDetails} of each
 * OpenTelemetry signal for an OpenLIT dev service running in a container discovered from
 * another application. There is one factory for each signal, so that an application
 * defining the connection details of one signal keeps getting the ones of the other signals.
 *
 * @param <D> the type of connection details of the signal
 */
abstract class OpenLitDiscoveredContainerConnectionDetailsFactory<D extends OtlpConnectionDetails>
        extends DiscoveredContainerConnectionDetailsFactory<D> {

    OpenLitDiscoveredContainerConnectionDetailsFactory() {
        super(OpenLitDevServicesAutoConfiguration.SERVICE_NAME);
    }

    /**
     * Provides the connection details for traces.
     */
    static class Tracing extends OpenLitDiscoveredContainerConnectionDetailsFactory<OtlpTracingConnectionDetails> {

        @Override
        protected OtlpTracingConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            OtlpEndpoints endpoints = OtlpEndpoints.of(container);
            return new OtlpTracingConnectionDetails() {

                @Override
                public String getTracesUrl(Protocol protocol) {
                    return endpoints.url(protocol, OtlpTracingConnectionDetails.TRACES_PATH);
                }

            };
        }

    }

    /**
     * Provides the connection details for metrics.
     */
    static class Metrics extends OpenLitDiscoveredContainerConnectionDetailsFactory<OtlpMetricsConnectionDetails> {

        @Override
        protected OtlpMetricsConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            OtlpEndpoints endpoints = OtlpEndpoints.of(container);
            return new OtlpMetricsConnectionDetails() {

                @Override
                public String getMetricsUrl(Protocol protocol) {
                    return endpoints.url(protocol, OtlpMetricsConnectionDetails.METRICS_PATH);
                }

            };
        }

    }

    /**
     * Provides the connection details for logs.
     */
    static class Logging extends OpenLitDiscoveredContainerConnectionDetailsFactory<OtlpLoggingConnectionDetails> {

        @Override
        protected OtlpLoggingConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            OtlpEndpoints endpoints = OtlpEndpoints.of(container);
            return new OtlpLoggingConnectionDetails() {

                @Override
                public String getLogsUrl(Protocol protocol) {
                    return endpoints.url(protocol, OtlpLoggingConnectionDetails.LOGS_PATH);
                }

            };
        }

    }

    /**
     * Where the discovered container receives OTLP data. The OpenLIT dev service doesn't
     * support SSL, so it's always plain HTTP.
     */
    private record OtlpEndpoints(String httpUrl, String grpcUrl) {

        static OtlpEndpoints of(DiscoveredContainer container) {
            return new OtlpEndpoints(
                    "http://%s:%d".formatted(container.host(), container.mappedPort(OpenLitContainer.OTLP_HTTP_PORT)),
                    "http://%s:%d".formatted(container.host(), container.mappedPort(OpenLitContainer.OTLP_GRPC_PORT)));
        }

        String url(Protocol protocol, String httpPath) {
            return switch (protocol) {
                case HTTP_PROTOBUF -> httpUrl + httpPath;
                case GRPC -> grpcUrl;
            };
        }

    }

}
