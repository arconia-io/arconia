package io.arconia.opentelemetry.testcontainers;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.testcontainers.service.connection.ContainerConnectionDetailsFactory;
import org.springframework.boot.testcontainers.service.connection.ContainerConnectionSource;
import org.testcontainers.grafana.LgtmStackContainer;

import io.arconia.opentelemetry.autoconfigure.exporter.otlp.OtlpConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.otlp.OtlpLoggingConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.otlp.OtlpMetricsConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp.OtlpTracingConnectionDetails;

/**
 * Base class for the factories creating the {@link OtlpConnectionDetails} of each
 * OpenTelemetry signal for Grafana LGTM containers. There is one factory for each signal, so
 * that an application defining the connection details of one signal keeps getting the
 * ones of the other signals from the container.
 *
 * @param <D> the type of connection details of the signal
 */
abstract class LgtmOtlpContainerConnectionDetailsFactory<D extends OtlpConnectionDetails>
        extends ContainerConnectionDetailsFactory<LgtmStackContainer, D> {

    LgtmOtlpContainerConnectionDetailsFactory() {
        super(ANY_CONNECTION_NAME);
    }

    /**
     * Provides the connection details for traces.
     */
    static class Tracing extends LgtmOtlpContainerConnectionDetailsFactory<OtlpTracingConnectionDetails> {

        @Override
        protected OtlpTracingConnectionDetails getContainerConnectionDetails(ContainerConnectionSource<LgtmStackContainer> source) {
            return new TracingConnectionDetails(source);
        }

    }

    /**
     * Provides the connection details for metrics.
     */
    static class Metrics extends LgtmOtlpContainerConnectionDetailsFactory<OtlpMetricsConnectionDetails> {

        @Override
        protected OtlpMetricsConnectionDetails getContainerConnectionDetails(ContainerConnectionSource<LgtmStackContainer> source) {
            return new MetricsConnectionDetails(source);
        }

    }

    /**
     * Provides the connection details for logs.
     */
    static class Logging extends LgtmOtlpContainerConnectionDetailsFactory<OtlpLoggingConnectionDetails> {

        @Override
        protected OtlpLoggingConnectionDetails getContainerConnectionDetails(ContainerConnectionSource<LgtmStackContainer> source) {
            return new LoggingConnectionDetails(source);
        }

    }

    /**
     * The connection details the signals share: where the container receives OTLP data, and
     * the bundle to connect with when it does so over SSL.
     */
    private abstract static class LgtmOtlpContainerConnectionDetails extends ContainerConnectionDetails<LgtmStackContainer> implements OtlpConnectionDetails {

        private LgtmOtlpContainerConnectionDetails(ContainerConnectionSource<LgtmStackContainer> source) {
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
            return getContainer().getOtlpHttpUrl();
        }

        private String grpcUrl() {
            return getContainer().getOtlpGrpcUrl();
        }

        @Override
        public @Nullable SslBundle getSslBundle() {
            return super.getSslBundle();
        }

    }

    private static final class TracingConnectionDetails extends LgtmOtlpContainerConnectionDetails implements OtlpTracingConnectionDetails {

        private TracingConnectionDetails(ContainerConnectionSource<LgtmStackContainer> source) {
            super(source);
        }

        @Override
        public String getTracesUrl(Protocol protocol) {
            return url(protocol, TRACES_PATH);
        }

    }

    private static final class MetricsConnectionDetails extends LgtmOtlpContainerConnectionDetails implements OtlpMetricsConnectionDetails {

        private MetricsConnectionDetails(ContainerConnectionSource<LgtmStackContainer> source) {
            super(source);
        }

        @Override
        public String getMetricsUrl(Protocol protocol) {
            return url(protocol, METRICS_PATH);
        }

    }

    private static final class LoggingConnectionDetails extends LgtmOtlpContainerConnectionDetails implements OtlpLoggingConnectionDetails {

        private LoggingConnectionDetails(ContainerConnectionSource<LgtmStackContainer> source) {
            super(source);
        }

        @Override
        public String getLogsUrl(Protocol protocol) {
            return url(protocol, LOGS_PATH);
        }

    }

}
