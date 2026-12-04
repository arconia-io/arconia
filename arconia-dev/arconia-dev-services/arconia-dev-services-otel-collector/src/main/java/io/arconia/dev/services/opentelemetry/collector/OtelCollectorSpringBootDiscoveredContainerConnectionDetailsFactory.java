package io.arconia.dev.services.opentelemetry.collector;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.service.connection.ConnectionDetails;
import org.springframework.boot.micrometer.metrics.autoconfigure.export.otlp.OtlpMetricsConnectionDetails;
import org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.otlp.OtlpTracingConnectionDetails;
import org.springframework.boot.opentelemetry.autoconfigure.logging.otlp.OtlpLoggingConnectionDetails;
import org.springframework.boot.ssl.SslBundle;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Base class for the factories providing the OTLP connection details of Spring Boot for an
 * OpenTelemetry Collector dev service running in a container discovered from another
 * application, one for each signal. They match the ones Spring Boot provides for a container the application starts
 * itself. Each signal is supported by its own Spring Boot module, which the application may not
 * have, so each factory refers to the types of that module only.
 *
 * @param <D> the type of connection details of the signal
 */
abstract class OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory<D extends ConnectionDetails>
        extends DiscoveredContainerConnectionDetailsFactory<D> {

    OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory() {
        super(OtelCollectorDevServicesAutoConfiguration.SERVICE_NAME);
    }

    /**
     * Provides the connection details for traces.
     */
    static class Tracing extends OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory<OtlpTracingConnectionDetails> {

        @Override
        protected OtlpTracingConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            OtelCollectorOtlpEndpoints endpoints = OtelCollectorOtlpEndpoints.of(container);
            return new OtlpTracingConnectionDetails() {

                @Override
                public String getUrl(org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.otlp.Transport transport) {
                    String url = switch (transport) {
                        case HTTP -> endpoints.httpUrl();
                        case GRPC -> endpoints.grpcUrl();
                    };
                    return url + "/v1/traces";
                }

                @Override
                public @Nullable SslBundle getSslBundle() {
                    return endpoints.sslBundle();
                }

            };
        }

    }

    /**
     * Provides the connection details for metrics, which Spring Boot exports over HTTP.
     */
    static class Metrics extends OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory<OtlpMetricsConnectionDetails> {

        @Override
        protected OtlpMetricsConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            OtelCollectorOtlpEndpoints endpoints = OtelCollectorOtlpEndpoints.of(container);
            return new OtlpMetricsConnectionDetails() {

                @Override
                public String getUrl() {
                    return endpoints.httpUrl() + "/v1/metrics";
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
    static class Logging extends OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory<OtlpLoggingConnectionDetails> {

        @Override
        protected OtlpLoggingConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            OtelCollectorOtlpEndpoints endpoints = OtelCollectorOtlpEndpoints.of(container);
            return new OtlpLoggingConnectionDetails() {

                @Override
                public String getUrl(org.springframework.boot.opentelemetry.autoconfigure.logging.otlp.Transport transport) {
                    String url = switch (transport) {
                        case HTTP -> endpoints.httpUrl();
                        case GRPC -> endpoints.grpcUrl();
                    };
                    return url + "/v1/logs";
                }

                @Override
                public @Nullable SslBundle getSslBundle() {
                    return endpoints.sslBundle();
                }

            };
        }

    }

}
