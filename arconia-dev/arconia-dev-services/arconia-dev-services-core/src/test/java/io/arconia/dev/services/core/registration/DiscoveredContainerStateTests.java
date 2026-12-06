package io.arconia.dev.services.core.registration;

import org.junit.jupiter.api.Test;

import static io.arconia.dev.services.core.registration.DevServicesTestSupport.discoveredContainer;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DiscoveredContainerState}.
 */
class DiscoveredContainerStateTests {

    @Test
    void containerIdAndHostComeFromTheDiscoveryWithoutInspectingTheContainer() {
        var containerState = new DiscoveredContainerState(discoveredContainer());

        assertThat(containerState.getContainerId()).isEqualTo("abc123");
        assertThat(containerState.getHost()).isEqualTo("localhost");
    }

}
