package io.arconia.dev.services.phoenix;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ssl.SslBundle;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp.OtlpTracingConnectionDetails;
import io.arconia.testcontainers.phoenix.PhoenixContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link PhoenixDiscoveredContainerConnectionDetailsFactory}.
 */
class PhoenixDiscoveredContainerConnectionDetailsFactoryTests {

    private static final String HOST = "docker.host";

    private static final int HTTP_MAPPED_PORT = 49152;

    private static final int GRPC_MAPPED_PORT = 49153;

    @Test
    void connectionDetailsUseHttpWithoutSsl() {
        OtlpTracingConnectionDetails connectionDetails = new PhoenixDiscoveredContainerConnectionDetailsFactory().getConnectionDetails(discoveredContainer(null));

        assertThat(connectionDetails).isNotNull();

        assertThat(connectionDetails.getTracesUrl(Protocol.HTTP_PROTOBUF)).isEqualTo("http://docker.host:49152/v1/traces");
        assertThat(connectionDetails.getTracesUrl(Protocol.GRPC)).isEqualTo("http://docker.host:49153");
        assertThat(connectionDetails.getSslBundle()).isNull();
    }

    @Test
    void connectionDetailsUseHttpsWithSsl() {
        SslBundle sslBundle = SslBundle.of(null);
        OtlpTracingConnectionDetails connectionDetails = new PhoenixDiscoveredContainerConnectionDetailsFactory().getConnectionDetails(discoveredContainer(sslBundle));

        assertThat(connectionDetails).isNotNull();

        assertThat(connectionDetails.getTracesUrl(Protocol.HTTP_PROTOBUF)).isEqualTo("https://docker.host:49152/v1/traces");
        assertThat(connectionDetails.getTracesUrl(Protocol.GRPC)).isEqualTo("https://docker.host:49153");
        assertThat(connectionDetails.getSslBundle()).isSameAs(sslBundle);
    }

    private static DiscoveredContainer discoveredContainer(@Nullable SslBundle sslBundle) {
        return DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id("abc123")
                .imageName("arizephoenix/phoenix:latest")
                .ports(List.of(
                        new ContainerInfo.ContainerPort("0.0.0.0", PhoenixContainer.HTTP_PORT, HTTP_MAPPED_PORT, "tcp"),
                        new ContainerInfo.ContainerPort("0.0.0.0", PhoenixContainer.OTLP_GRPC_PORT, GRPC_MAPPED_PORT, "tcp")))
                .labels(Map.of(DevServiceLabels.NAME, PhoenixDevServicesAutoConfiguration.SERVICE_NAME))
                .state("running")
                .status("running")
                .build()).host(HOST).sslBundle(sslBundle).build();
    }

}
