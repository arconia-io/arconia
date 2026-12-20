package io.arconia.dev.services.core.registration;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.core.TestDevServicesProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * Unit tests for {@link DiscoveredContainer}.
 */
class DiscoveredContainerTests {

    @Test
    void whenContainerInfoIsNullThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> DiscoveredContainer.builder().host("localhost").build())
                .withMessageContaining("containerInfo cannot be null");
    }

    @Test
    void whenHostIsEmptyThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> DiscoveredContainer.builder().containerInfo(containerInfo()).host("").build())
                .withMessageContaining("host cannot be null or empty");
    }

    @Test
    void whenContainerIsLabelledWithDevServiceNameThenReturnIt() {
        var container = DevServicesTestSupport.discoveredContainer("shared");

        assertThat(container.getServiceName()).isEqualTo("shared");
        assertThat(container).hasToString("discovered container abc123 of dev service 'shared'");
    }

    @Test
    void whenContainerHasNoDevServiceNameLabelThenReturnNull() {
        assertThat(discovered(containerInfo()).getServiceName()).isNull();
    }

    @Test
    void whenPropertiesAreOfTheGivenTypeThenReturnThem() {
        var container = DiscoveredContainer.builder().containerInfo(containerInfo()).host("localhost")
                .properties(TestDevServicesProperties.FRAMEWORK).build();

        assertThat(container.getProperties(TestDevServicesProperties.class)).isSameAs(TestDevServicesProperties.FRAMEWORK);
    }

    @Test
    void whenPropertiesAreNotOfTheGivenTypeThenThrow() {
        var container = DiscoveredContainer.builder().containerInfo(containerInfo()).host("localhost")
                .properties(TestDevServicesProperties.FRAMEWORK).build();

        assertThatIllegalStateException()
                .isThrownBy(() -> container.getProperties(OtherProperties.class))
                .withMessageContaining("The properties of the dev service are not of type");
    }

    @Test
    void whenPropertiesAreNotSetThenThrow() {
        assertThatIllegalStateException()
                .isThrownBy(() -> discovered(containerInfo()).getProperties(TestDevServicesProperties.class))
                .withMessageContaining("The properties of the dev service are not of type");
    }

    @Test
    void whenContainerPortIsMappedThenReturnHostPort() {
        var container = discovered(containerInfo());

        assertThat(container.getMappedPort(5432)).isEqualTo(54321);
    }

    @Test
    void whenContainerPortIsNotMappedThenThrow() {
        var container = discovered(containerInfo());

        assertThatIllegalStateException()
                .isThrownBy(() -> container.getMappedPort(8080))
                .withMessageContaining("No host port mapped to container port 8080");
    }

    @Test
    void whenContainerPortIsMappedForMultipleIpFamiliesThenIpv4BindingWins() {
        var container = DiscoveredContainer.builder().containerInfo(containerInfo(List.of(
                new ContainerInfo.ContainerPort("::", 5432, 54322, "tcp"),
                new ContainerInfo.ContainerPort("0.0.0.0", 5432, 54321, "tcp")))).host("localhost").build();

        assertThat(container.getMappedPort(5432)).isEqualTo(54321);
    }

    @Test
    void whenContainerPortIsMappedForBothTcpAndUdpThenTcpMappingWins() {
        var container = DiscoveredContainer.builder().containerInfo(containerInfo(List.of(
                new ContainerInfo.ContainerPort("0.0.0.0", 5432, 54322, "udp"),
                new ContainerInfo.ContainerPort("0.0.0.0", 5432, 54321, "tcp")))).host("localhost").build();

        assertThat(container.getMappedPort(5432)).isEqualTo(54321);
    }

    @Test
    void whenContainerPortIsMappedOnlyOverUdpThenThrow() {
        var container = discovered(containerInfo(List.of(
                new ContainerInfo.ContainerPort("0.0.0.0", 5432, 54321, "udp"))));

        assertThatIllegalStateException()
                .isThrownBy(() -> container.getMappedPort(5432))
                .withMessageContaining("No host port mapped to container port 5432");
    }

    private static DiscoveredContainer discovered(ContainerInfo containerInfo) {
        return DiscoveredContainer.builder().containerInfo(containerInfo).host("localhost").build();
    }

    private static ContainerInfo containerInfo() {
        return containerInfo(List.of(
                new ContainerInfo.ContainerPort("0.0.0.0", 5432, 54321, "tcp"),
                new ContainerInfo.ContainerPort(null, 9090, null, "tcp")));
    }

    private static ContainerInfo containerInfo(List<ContainerInfo.ContainerPort> ports) {
        return ContainerInfo.builder()
                .id("abc123")
                .imageName("postgres:latest")
                .names(List.of("shared-postgres"))
                .ports(ports)
                .labels(Map.of())
                .state("running")
                .status("running")
                .build();
    }

    static class OtherProperties extends TestDevServicesProperties {}

}
