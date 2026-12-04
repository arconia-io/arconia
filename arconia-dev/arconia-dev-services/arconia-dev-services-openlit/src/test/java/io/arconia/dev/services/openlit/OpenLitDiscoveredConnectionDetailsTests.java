package io.arconia.dev.services.openlit;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.testcontainers.openlit.OpenLitContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * Unit tests for {@link OpenLitDiscoveredConnectionDetails}.
 */
class OpenLitDiscoveredConnectionDetailsTests {

    private static final String HOST = "docker.host";

    private static final int HTTP_MAPPED_PORT = 49152;

    private static final int GRPC_MAPPED_PORT = 49153;

    @Test
    void connectionDetailsUseTheHttpPortForHttpProtobuf() {
        var connectionDetails = new OpenLitDiscoveredConnectionDetails(discoveredContainer(List.of(
                new ContainerInfo.ContainerPort("0.0.0.0", OpenLitContainer.OTLP_HTTP_PORT, HTTP_MAPPED_PORT, "tcp"),
                new ContainerInfo.ContainerPort("0.0.0.0", OpenLitContainer.OTLP_GRPC_PORT, GRPC_MAPPED_PORT, "tcp"))));

        assertThat(connectionDetails.getTracesUrl(Protocol.HTTP_PROTOBUF)).isEqualTo("http://docker.host:49152/v1/traces");
        assertThat(connectionDetails.getMetricsUrl(Protocol.HTTP_PROTOBUF)).isEqualTo("http://docker.host:49152/v1/metrics");
        assertThat(connectionDetails.getLogsUrl(Protocol.HTTP_PROTOBUF)).isEqualTo("http://docker.host:49152/v1/logs");
    }

    @Test
    void connectionDetailsUseTheGrpcPortForGrpc() {
        var connectionDetails = new OpenLitDiscoveredConnectionDetails(discoveredContainer(List.of(
                new ContainerInfo.ContainerPort("0.0.0.0", OpenLitContainer.OTLP_HTTP_PORT, HTTP_MAPPED_PORT, "tcp"),
                new ContainerInfo.ContainerPort("0.0.0.0", OpenLitContainer.OTLP_GRPC_PORT, GRPC_MAPPED_PORT, "tcp"))));

        assertThat(connectionDetails.getTracesUrl(Protocol.GRPC)).isEqualTo("http://docker.host:49153");
        assertThat(connectionDetails.getMetricsUrl(Protocol.GRPC)).isEqualTo("http://docker.host:49153");
        assertThat(connectionDetails.getLogsUrl(Protocol.GRPC)).isEqualTo("http://docker.host:49153");
    }

    @Test
    void whenAnOtlpPortIsNotPublishedThenTheContainerCannotBeUsed() {
        DiscoveredContainer container = discoveredContainer(List.of(
                new ContainerInfo.ContainerPort("0.0.0.0", OpenLitContainer.OTLP_HTTP_PORT, HTTP_MAPPED_PORT, "tcp")));

        assertThatIllegalStateException()
                .isThrownBy(() -> new OpenLitDiscoveredConnectionDetails(container))
                .withMessageContaining("No host port mapped to container port " + OpenLitContainer.OTLP_GRPC_PORT);
    }

    private static DiscoveredContainer discoveredContainer(List<ContainerInfo.ContainerPort> ports) {
        return DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id("abc123")
                .imageName("ghcr.io/openlit/openlit:latest")
                .ports(ports)
                .state("running")
                .status("running")
                .build()).host(HOST).build();
    }

}
