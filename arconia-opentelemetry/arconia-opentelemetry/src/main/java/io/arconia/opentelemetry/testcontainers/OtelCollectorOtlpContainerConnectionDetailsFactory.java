package io.arconia.opentelemetry.testcontainers;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.testcontainers.service.connection.ContainerConnectionDetailsFactory;
import org.springframework.boot.testcontainers.service.connection.ContainerConnectionSource;
import org.testcontainers.containers.Container;

import io.arconia.opentelemetry.autoconfigure.exporter.otlp.OtlpConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.otlp.OtlpLoggingConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.otlp.OtlpMetricsConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp.OtlpTracingConnectionDetails;

import static io.arconia.opentelemetry.autoconfigure.exporter.otlp.OtlpConnectionDetails.DEFAULT_GRPC_PORT;
import static io.arconia.opentelemetry.autoconfigure.exporter.otlp.OtlpConnectionDetails.DEFAULT_HTTP_PORT;

/**
 * Base class for the factories creating the {@link OtlpConnectionDetails} of each
 * OpenTelemetry signal for OpenTelemetry Collector containers. There is one factory for each signal, so
 * that an application defining the connection details of one signal keeps getting the
 * ones of the other signals from the container.
 *
 * @param <D> the type of connection details of the signal
 */
abstract class OtelCollectorOtlpContainerConnectionDetailsFactory<D extends OtlpConnectionDetails>
        extends ContainerConnectionDetailsFactory<Container<?>, D> {

    private static final String CONNECTION_NAME = "otel/opentelemetry-collector-contrib";

    OtelCollectorOtlpContainerConnectionDetailsFactory() {
        super(CONNECTION_NAME);
    }

    /**
     * Provides the connection details for traces.
     */
    static class Tracing extends OtelCollectorOtlpContainerConnectionDetailsFactory<OtlpTracingConnectionDetails> {

        @Override
        protected OtlpTracingConnectionDetails getContainerConnectionDetails(ContainerConnectionSource<Container<?>> source) {
            return new TracingConnectionDetails(source);
        }

    }

    /**
     * Provides the connection details for metrics.
     */
    static class Metrics extends OtelCollectorOtlpContainerConnectionDetailsFactory<OtlpMetricsConnectionDetails> {

        @Override
        protected OtlpMetricsConnectionDetails getContainerConnectionDetails(ContainerConnectionSource<Container<?>> source) {
            return new MetricsConnectionDetails(source);
        }

    }

    /**
     * Provides the connection details for logs.
     */
    static class Logging extends OtelCollectorOtlpContainerConnectionDetailsFactory<OtlpLoggingConnectionDetails> {

        @Override
        protected OtlpLoggingConnectionDetails getContainerConnectionDetails(ContainerConnectionSource<Container<?>> source) {
            return new LoggingConnectionDetails(source);
        }

    }

    /**
     * The connection details the signals share: where the container receives OTLP data, and
     * the bundle to connect with when it does so over SSL.
     */
    private abstract static class OtelCollectorOtlpContainerConnectionDetails extends ContainerConnectionDetails<Container<?>> implements OtlpConnectionDetails {

        private OtelCollectorOtlpContainerConnectionDetails(ContainerConnectionSource<Container<?>> source) {
            super(source);
        }

        String url(Protocol protocol, String httpPath) {
            String url = switch (protocol) {
                case HTTP_PROTOBUF -> httpUrl() + httpPath;
                case GRPC -> grpcUrl();
            };
            return getSslBundle() != null ? url.replaceFirst("^http://", "https://") : url;
        }

        private String httpUrl() {
            return "http://%s:%d".formatted(getContainer().getHost(), getContainer().getMappedPort(DEFAULT_HTTP_PORT));
        }

        private String grpcUrl() {
            return "http://%s:%d".formatted(getContainer().getHost(), getContainer().getMappedPort(DEFAULT_GRPC_PORT));
        }

        @Override
        public @Nullable SslBundle getSslBundle() {
            return super.getSslBundle();
        }

    }

    private static final class TracingConnectionDetails extends OtelCollectorOtlpContainerConnectionDetails implements OtlpTracingConnectionDetails {

        private TracingConnectionDetails(ContainerConnectionSource<Container<?>> source) {
            super(source);
        }

        @Override
        public String getTracesUrl(Protocol protocol) {
            return url(protocol, TRACES_PATH);
        }

    }

    private static final class MetricsConnectionDetails extends OtelCollectorOtlpContainerConnectionDetails implements OtlpMetricsConnectionDetails {

        private MetricsConnectionDetails(ContainerConnectionSource<Container<?>> source) {
            super(source);
        }

        @Override
        public String getMetricsUrl(Protocol protocol) {
            return url(protocol, METRICS_PATH);
        }

    }

    private static final class LoggingConnectionDetails extends OtelCollectorOtlpContainerConnectionDetails implements OtlpLoggingConnectionDetails {

        private LoggingConnectionDetails(ContainerConnectionSource<Container<?>> source) {
            super(source);
        }

        @Override
        public String getLogsUrl(Protocol protocol) {
            return url(protocol, LOGS_PATH);
        }

    }

}
