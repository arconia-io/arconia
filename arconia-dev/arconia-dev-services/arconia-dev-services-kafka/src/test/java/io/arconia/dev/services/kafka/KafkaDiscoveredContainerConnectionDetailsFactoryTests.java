package io.arconia.dev.services.kafka;

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ssl.SslBundle;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.core.registration.DiscoveredContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link KafkaDiscoveredContainerConnectionDetailsFactory}.
 */
class KafkaDiscoveredContainerConnectionDetailsFactoryTests {

    private static final String HOST = "docker.host";

    private static final int MAPPED_PORT = 49152;

    private final KafkaDiscoveredContainerConnectionDetailsFactory factory = new KafkaDiscoveredContainerConnectionDetailsFactory();

    @Test
    void connectionDetailsUsePlaintextWithoutSsl() {
        var connectionDetails = factory.getConnectionDetails(discoveredContainer(null));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getBootstrapServers()).containsExactly("docker.host:49152");
        assertThat(connectionDetails.getSecurityProtocol()).isEqualTo("PLAINTEXT");
        assertThat(connectionDetails.getSslBundle()).isNull();
    }

    @Test
    void connectionDetailsUseSslWithSsl() {
        SslBundle sslBundle = SslBundle.of(null);
        var connectionDetails = factory.getConnectionDetails(discoveredContainer(sslBundle));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getBootstrapServers()).containsExactly("docker.host:49152");
        assertThat(connectionDetails.getSecurityProtocol()).isEqualTo("SSL");
        assertThat(connectionDetails.getSslBundle()).isSameAs(sslBundle);
    }

    private static DiscoveredContainer discoveredContainer(@Nullable SslBundle sslBundle) {
        return DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id("abc123")
                .imageName("apache/kafka-native:latest")
                .ports(List.of(new ContainerInfo.ContainerPort("0.0.0.0", KafkaDevServicesAutoConfiguration.KAFKA_PORT, MAPPED_PORT, "tcp")))
                .labels(Map.of(DevServiceLabels.NAME, KafkaDevServicesAutoConfiguration.SERVICE_NAME))
                .state("running")
                .status("running")
                .build()).host(HOST).sslBundle(sslBundle).build();
    }

}
