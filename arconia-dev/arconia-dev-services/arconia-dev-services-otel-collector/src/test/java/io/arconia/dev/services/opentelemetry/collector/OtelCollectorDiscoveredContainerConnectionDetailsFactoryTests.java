package io.arconia.dev.services.opentelemetry.collector;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OtelCollectorDiscoveredContainerConnectionDetailsFactory}.
 */
class OtelCollectorDiscoveredContainerConnectionDetailsFactoryTests {

    private static final String HOST = "docker.host";

    private static final int HTTP_MAPPED_PORT = 49152;

    private static final int GRPC_MAPPED_PORT = 49153;

    @Test
    void connectionDetailsUseHttp() {
        DiscoveredContainer container = discoveredContainer();
        var tracing = new OtelCollectorDiscoveredContainerConnectionDetailsFactory.Tracing().getConnectionDetails(container);
        var metrics = new OtelCollectorDiscoveredContainerConnectionDetailsFactory.Metrics().getConnectionDetails(container);
        var logging = new OtelCollectorDiscoveredContainerConnectionDetailsFactory.Logging().getConnectionDetails(container);

        assertThat(tracing).isNotNull();
        assertThat(metrics).isNotNull();
        assertThat(logging).isNotNull();
        assertThat(tracing.getTracesUrl(Protocol.HTTP_PROTOBUF)).isEqualTo("http://docker.host:49152/v1/traces");
        assertThat(metrics.getMetricsUrl(Protocol.HTTP_PROTOBUF)).isEqualTo("http://docker.host:49152/v1/metrics");
        assertThat(logging.getLogsUrl(Protocol.GRPC)).isEqualTo("http://docker.host:49153");
        assertThat(tracing.getSslBundle()).isNull();
        assertThat(metrics.getSslBundle()).isNull();
        assertThat(logging.getSslBundle()).isNull();
    }

    private static DiscoveredContainer discoveredContainer() {
        return DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id("abc123")
                .imageName("otel/opentelemetry-collector-contrib:latest")
                .ports(List.of(
                        new ContainerInfo.ContainerPort("0.0.0.0", ArconiaOtelCollectorContainer.OTLP_HTTP_PORT, HTTP_MAPPED_PORT, "tcp"),
                        new ContainerInfo.ContainerPort("0.0.0.0", ArconiaOtelCollectorContainer.OTLP_GRPC_PORT, GRPC_MAPPED_PORT, "tcp")))
                .labels(Map.of(DevServiceLabels.NAME, OtelCollectorDevServicesAutoConfiguration.SERVICE_NAME))
                .state("running")
                .status("running")
                .build()).host(HOST).build();
    }

}
