package io.arconia.dev.services.unleash;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.core.registration.DiscoveredContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link UnleashDiscoveredContainerConnectionDetailsFactory}.
 */
class UnleashDiscoveredContainerConnectionDetailsFactoryTests {

    private final UnleashDiscoveredContainerConnectionDetailsFactory factory = new UnleashDiscoveredContainerConnectionDetailsFactory();

    @Test
    void whenContainerDiscoveredThenConnectionDetailsPointToItsApiWithoutAToken() {
        var container = DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id("abc123")
                .imageName("unleashorg/unleash-server:latest")
                .ports(List.of(new ContainerInfo.ContainerPort("0.0.0.0", 4242, 49152, "tcp")))
                .labels(Map.of(DevServiceLabels.NAME, UnleashDevServicesAutoConfiguration.SERVICE_NAME))
                .state("running")
                .status("running")
                .build()).host("docker.host").properties(new UnleashDevServicesProperties()).build();

        var connectionDetails = factory.getConnectionDetails(container);

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getUrl()).hasToString("http://docker.host:49152/api");
        assertThat(connectionDetails.getApiToken()).isNull();
    }

}
