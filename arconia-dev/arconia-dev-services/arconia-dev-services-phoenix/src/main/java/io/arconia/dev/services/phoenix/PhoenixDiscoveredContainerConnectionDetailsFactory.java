package io.arconia.dev.services.phoenix;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp.OtlpTracingConnectionDetails;
import io.arconia.testcontainers.phoenix.PhoenixContainer;

/**
 * Provides the {@link OtlpTracingConnectionDetails} for a Phoenix dev service running in a
 * container discovered from another application. Phoenix supports OpenTelemetry traces only.
 */
class PhoenixDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<OtlpTracingConnectionDetails> {

    PhoenixDiscoveredContainerConnectionDetailsFactory() {
        super(PhoenixDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected OtlpTracingConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new PhoenixDiscoveredConnectionDetails(container);
    }

    private static final class PhoenixDiscoveredConnectionDetails implements OtlpTracingConnectionDetails {

        private final String httpUrl;

        private final String grpcUrl;

        private PhoenixDiscoveredConnectionDetails(DiscoveredContainer container) {
            this.httpUrl = "http://%s:%d".formatted(container.getHost(), container.getMappedPort(PhoenixContainer.HTTP_PORT));
            this.grpcUrl = "http://%s:%d".formatted(container.getHost(), container.getMappedPort(PhoenixContainer.OTLP_GRPC_PORT));
        }

        @Override
        public String getTracesUrl(Protocol protocol) {
            return switch (protocol) {
                case HTTP_PROTOBUF -> httpUrl + TRACES_PATH;
                case GRPC -> grpcUrl;
            };
        }

    }

}
