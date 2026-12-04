package io.arconia.dev.services.opentelemetry.collector;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.otlp.Transport;
import org.springframework.boot.ssl.SslBundle;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.core.registration.DiscoveredContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory}.
 */
class OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactoryTests {

    private static final String HOST = "docker.host";

    private static final int HTTP_MAPPED_PORT = 49152;

    private static final int GRPC_MAPPED_PORT = 49153;

    @Test
    void connectionDetailsUseHttpWithoutSsl() {
        DiscoveredContainer container = discoveredContainer(null);
        var tracing = new OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory.Tracing().getConnectionDetails(container);
        var metrics = new OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory.Metrics().getConnectionDetails(container);
        var logging = new OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory.Logging().getConnectionDetails(container);

        assertThat(tracing).isNotNull();
        assertThat(metrics).isNotNull();
        assertThat(logging).isNotNull();
        // The same URLs Spring Boot builds for a container the application starts itself.
        assertThat(tracing.getUrl(Transport.HTTP)).isEqualTo("http://docker.host:49152/v1/traces");
        assertThat(tracing.getUrl(Transport.GRPC)).isEqualTo("http://docker.host:49153/v1/traces");
        assertThat(metrics.getUrl()).isEqualTo("http://docker.host:49152/v1/metrics");
        assertThat(logging.getUrl(org.springframework.boot.opentelemetry.autoconfigure.logging.otlp.Transport.GRPC))
                .isEqualTo("http://docker.host:49153/v1/logs");
        assertThat(tracing.getSslBundle()).isNull();
        assertThat(metrics.getSslBundle()).isNull();
        assertThat(logging.getSslBundle()).isNull();
    }

    @Test
    void connectionDetailsUseHttpsWithSsl() {
        SslBundle sslBundle = SslBundle.of(null);
        DiscoveredContainer container = discoveredContainer(sslBundle);
        var tracing = new OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory.Tracing().getConnectionDetails(container);
        var metrics = new OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory.Metrics().getConnectionDetails(container);
        var logging = new OtelCollectorSpringBootDiscoveredContainerConnectionDetailsFactory.Logging().getConnectionDetails(container);

        assertThat(tracing).isNotNull();
        assertThat(metrics).isNotNull();
        assertThat(logging).isNotNull();
        assertThat(tracing.getUrl(Transport.HTTP)).isEqualTo("https://docker.host:49152/v1/traces");
        assertThat(metrics.getUrl()).isEqualTo("https://docker.host:49152/v1/metrics");
        assertThat(logging.getUrl(org.springframework.boot.opentelemetry.autoconfigure.logging.otlp.Transport.HTTP))
                .isEqualTo("https://docker.host:49152/v1/logs");
        assertThat(tracing.getSslBundle()).isSameAs(sslBundle);
        assertThat(metrics.getSslBundle()).isSameAs(sslBundle);
        assertThat(logging.getSslBundle()).isSameAs(sslBundle);
    }

    private static DiscoveredContainer discoveredContainer(@Nullable SslBundle sslBundle) {
        return DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id("abc123")
                .imageName("otel/opentelemetry-collector-contrib:latest")
                .labels(Map.of(DevServiceLabels.NAME, OtelCollectorDevServicesAutoConfiguration.SERVICE_NAME))
                .ports(List.of(
                        new ContainerInfo.ContainerPort("0.0.0.0", ArconiaOtelCollectorContainer.OTLP_HTTP_PORT, HTTP_MAPPED_PORT, "tcp"),
                        new ContainerInfo.ContainerPort("0.0.0.0", ArconiaOtelCollectorContainer.OTLP_GRPC_PORT, GRPC_MAPPED_PORT, "tcp")))
                .state("running")
                .status("running")
                .build()).host(HOST).sslBundle(sslBundle).build();
    }

}
