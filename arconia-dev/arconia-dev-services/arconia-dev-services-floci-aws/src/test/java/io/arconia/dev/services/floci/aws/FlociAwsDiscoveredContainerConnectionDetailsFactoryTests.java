package io.arconia.dev.services.floci.aws;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.floci.testcontainers.FlociContainer;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.core.registration.DiscoveredContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link FlociAwsDiscoveredContainerConnectionDetailsFactory}.
 */
class FlociAwsDiscoveredContainerConnectionDetailsFactoryTests {

    private static final String HOST = "docker.host";

    private static final int MAPPED_PORT = 49152;

    private final FlociAwsDiscoveredContainerConnectionDetailsFactory factory = new FlociAwsDiscoveredContainerConnectionDetailsFactory();

    @Test
    void connectionDetailsUseTheDefaultRegion() {
        var connectionDetails = factory.getConnectionDetails(discoveredContainer(new FlociAwsDevServicesProperties()));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getEndpoint()).hasToString("http://docker.host:49152");
        assertThat(connectionDetails.getRegion()).isEqualTo("us-east-1");
    }

    @Test
    void connectionDetailsUseTheRegionConfiguredThroughTheEnvironment() {
        var properties = new FlociAwsDevServicesProperties();
        properties.setEnvironment(Map.of("FLOCI_DEFAULT_REGION", "eu-west-1"));

        var connectionDetails = factory.getConnectionDetails(discoveredContainer(properties));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getRegion()).isEqualTo("eu-west-1");
    }

    private static DiscoveredContainer discoveredContainer(FlociAwsDevServicesProperties properties) {
        return DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id("abc123")
                .imageName("floci/floci:latest")
                .ports(List.of(new ContainerInfo.ContainerPort("0.0.0.0", FlociContainer.PORT, MAPPED_PORT, "tcp")))
                .labels(Map.of(DevServiceLabels.NAME, FlociAwsDevServicesAutoConfiguration.SERVICE_NAME))
                .state("running")
                .status("running")
                .build()).host(HOST).properties(properties).build();
    }

}
