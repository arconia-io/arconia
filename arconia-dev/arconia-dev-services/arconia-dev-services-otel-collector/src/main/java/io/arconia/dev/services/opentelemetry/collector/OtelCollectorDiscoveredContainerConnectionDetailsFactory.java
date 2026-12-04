package io.arconia.dev.services.opentelemetry.collector;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.ssl.SslBundle;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.OtlpConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.otlp.OtlpLoggingConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.otlp.OtlpMetricsConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp.OtlpTracingConnectionDetails;

/**
 * Base class for the factories providing the {@link OtlpConnectionDetails} of each
 * OpenTelemetry signal for a OpenTelemetry Collector dev service running in a container discovered from
 * another application. There is one factory for each signal, so that an application
 * defining the connection details of one signal keeps getting the ones of the other signals.
 *
 * @param <D> the type of connection details of the signal
 */
abstract class OtelCollectorDiscoveredContainerConnectionDetailsFactory<D extends OtlpConnectionDetails>
        extends DiscoveredContainerConnectionDetailsFactory<D> {

    OtelCollectorDiscoveredContainerConnectionDetailsFactory() {
        super(OtelCollectorDevServicesAutoConfiguration.SERVICE_NAME);
    }

    /**
     * Provides the connection details for traces.
     */
    static class Tracing extends OtelCollectorDiscoveredContainerConnectionDetailsFactory<OtlpTracingConnectionDetails> {

        @Override
        protected OtlpTracingConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            OtlpEndpoints endpoints = OtlpEndpoints.of(container);
            return new OtlpTracingConnectionDetails() {

                @Override
                public String getTracesUrl(Protocol protocol) {
                    return endpoints.url(protocol, OtlpTracingConnectionDetails.TRACES_PATH);
                }

                @Override
                public @Nullable SslBundle getSslBundle() {
                    return endpoints.sslBundle();
                }

            };
        }

    }

    /**
     * Provides the connection details for metrics.
     */
    static class Metrics extends OtelCollectorDiscoveredContainerConnectionDetailsFactory<OtlpMetricsConnectionDetails> {

        @Override
        protected OtlpMetricsConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            OtlpEndpoints endpoints = OtlpEndpoints.of(container);
            return new OtlpMetricsConnectionDetails() {

                @Override
                public String getMetricsUrl(Protocol protocol) {
                    return endpoints.url(protocol, OtlpMetricsConnectionDetails.METRICS_PATH);
                }

                @Override
                public @Nullable SslBundle getSslBundle() {
                    return endpoints.sslBundle();
                }

            };
        }

    }

    /**
     * Provides the connection details for logs.
     */
    static class Logging extends OtelCollectorDiscoveredContainerConnectionDetailsFactory<OtlpLoggingConnectionDetails> {

        @Override
        protected OtlpLoggingConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            OtlpEndpoints endpoints = OtlpEndpoints.of(container);
            return new OtlpLoggingConnectionDetails() {

                @Override
                public String getLogsUrl(Protocol protocol) {
                    return endpoints.url(protocol, OtlpLoggingConnectionDetails.LOGS_PATH);
                }

                @Override
                public @Nullable SslBundle getSslBundle() {
                    return endpoints.sslBundle();
                }

            };
        }

    }

    /**
     * Where the discovered container receives OTLP data, over HTTPS when the dev service is
     * secured with SSL.
     */
    private record OtlpEndpoints(String httpUrl, String grpcUrl, @Nullable SslBundle sslBundle) {

        static OtlpEndpoints of(DiscoveredContainer container) {
            String scheme = (container.sslBundle() != null) ? "https" : "http";
            return new OtlpEndpoints(
                    "%s://%s:%d".formatted(scheme, container.host(), container.mappedPort(ArconiaOtelCollectorContainer.OTLP_HTTP_PORT)),
                    "%s://%s:%d".formatted(scheme, container.host(), container.mappedPort(ArconiaOtelCollectorContainer.OTLP_GRPC_PORT)),
                    container.sslBundle());
        }

        String url(Protocol protocol, String httpPath) {
            return switch (protocol) {
                case HTTP_PROTOBUF -> httpUrl + httpPath;
                case GRPC -> grpcUrl;
            };
        }

    }

}
