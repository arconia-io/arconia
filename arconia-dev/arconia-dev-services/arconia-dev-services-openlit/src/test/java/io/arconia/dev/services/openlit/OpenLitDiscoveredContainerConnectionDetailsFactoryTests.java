package io.arconia.dev.services.openlit;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.testcontainers.openlit.OpenLitContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * Unit tests for {@link OpenLitDiscoveredContainerConnectionDetailsFactory}.
 */
class OpenLitDiscoveredContainerConnectionDetailsFactoryTests {

    private static final String HOST = "docker.host";

    private static final int HTTP_MAPPED_PORT = 49152;

    private static final int GRPC_MAPPED_PORT = 49153;

    @Test
    void connectionDetailsUseTheHttpPortForHttpProtobuf() {
        DiscoveredContainer container = discoveredContainer(List.of(
                new ContainerInfo.ContainerPort("0.0.0.0", OpenLitContainer.OTLP_HTTP_PORT, HTTP_MAPPED_PORT, "tcp"),
                new ContainerInfo.ContainerPort("0.0.0.0", OpenLitContainer.OTLP_GRPC_PORT, GRPC_MAPPED_PORT, "tcp")));
        var tracing = new OpenLitDiscoveredContainerConnectionDetailsFactory.Tracing().getConnectionDetails(container);
        var metrics = new OpenLitDiscoveredContainerConnectionDetailsFactory.Metrics().getConnectionDetails(container);
        var logging = new OpenLitDiscoveredContainerConnectionDetailsFactory.Logging().getConnectionDetails(container);
        assertThat(tracing).isNotNull();
        assertThat(metrics).isNotNull();
        assertThat(logging).isNotNull();

        assertThat(tracing.getTracesUrl(Protocol.HTTP_PROTOBUF)).isEqualTo("http://docker.host:49152/v1/traces");
        assertThat(metrics.getMetricsUrl(Protocol.HTTP_PROTOBUF)).isEqualTo("http://docker.host:49152/v1/metrics");
        assertThat(logging.getLogsUrl(Protocol.HTTP_PROTOBUF)).isEqualTo("http://docker.host:49152/v1/logs");
    }

    @Test
    void connectionDetailsUseTheGrpcPortForGrpc() {
        DiscoveredContainer container = discoveredContainer(List.of(
                new ContainerInfo.ContainerPort("0.0.0.0", OpenLitContainer.OTLP_HTTP_PORT, HTTP_MAPPED_PORT, "tcp"),
                new ContainerInfo.ContainerPort("0.0.0.0", OpenLitContainer.OTLP_GRPC_PORT, GRPC_MAPPED_PORT, "tcp")));
        var tracing = new OpenLitDiscoveredContainerConnectionDetailsFactory.Tracing().getConnectionDetails(container);
        var metrics = new OpenLitDiscoveredContainerConnectionDetailsFactory.Metrics().getConnectionDetails(container);
        var logging = new OpenLitDiscoveredContainerConnectionDetailsFactory.Logging().getConnectionDetails(container);
        assertThat(tracing).isNotNull();
        assertThat(metrics).isNotNull();
        assertThat(logging).isNotNull();

        assertThat(tracing.getTracesUrl(Protocol.GRPC)).isEqualTo("http://docker.host:49153");
        assertThat(metrics.getMetricsUrl(Protocol.GRPC)).isEqualTo("http://docker.host:49153");
        assertThat(logging.getLogsUrl(Protocol.GRPC)).isEqualTo("http://docker.host:49153");
    }

    @Test
    void whenAnOtlpPortIsNotPublishedThenTheContainerCannotBeUsed() {
        DiscoveredContainer container = discoveredContainer(List.of(
                new ContainerInfo.ContainerPort("0.0.0.0", OpenLitContainer.OTLP_HTTP_PORT, HTTP_MAPPED_PORT, "tcp")));

        assertThatIllegalStateException()
                .isThrownBy(() -> new OpenLitDiscoveredContainerConnectionDetailsFactory.Tracing().getConnectionDetails(container))
                .withMessageContaining("No host port mapped to container port " + OpenLitContainer.OTLP_GRPC_PORT);
    }

    private static DiscoveredContainer discoveredContainer(List<ContainerInfo.ContainerPort> ports) {
        return DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id("abc123")
                .imageName("ghcr.io/openlit/openlit:latest")
                .ports(ports)
                .labels(Map.of(DevServiceLabels.NAME, OpenLitDevServicesAutoConfiguration.SERVICE_NAME))
                .state("running")
                .status("running")
                .build()).host(HOST).build();
    }

}
