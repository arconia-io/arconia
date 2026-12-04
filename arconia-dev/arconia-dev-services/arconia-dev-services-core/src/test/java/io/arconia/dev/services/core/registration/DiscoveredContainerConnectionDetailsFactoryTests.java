package io.arconia.dev.services.core.registration;

import org.junit.jupiter.api.Test;

import io.arconia.dev.services.core.registration.DevServicesTestSupport.SharedConnectionDetails;
import io.arconia.dev.services.core.registration.DevServicesTestSupport.SharedConnectionDetailsFactory;

import static io.arconia.dev.services.core.registration.DevServicesTestSupport.discoveredContainer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link DiscoveredContainerConnectionDetailsFactory}.
 */
class DiscoveredContainerConnectionDetailsFactoryTests {

    private final SharedConnectionDetailsFactory factory = new SharedConnectionDetailsFactory();

    @Test
    void whenContainerRunsTheDevServiceOfTheFactoryThenConnectionDetailsAreProvided() {
        SharedConnectionDetails connectionDetails = factory.getConnectionDetails(discoveredContainer("shared"));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.address()).isEqualTo("localhost:54321");
    }

    @Test
    void whenContainerRunsAnotherDevServiceThenNoConnectionDetailsAreProvided() {
        assertThat(factory.getConnectionDetails(discoveredContainer("other"))).isNull();
    }

    @Test
    void whenServiceNameIsEmptyThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new DiscoveredContainerConnectionDetailsFactory<SharedConnectionDetails>("") {
                    @Override
                    protected SharedConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
                        return new SharedConnectionDetails("none");
                    }
                })
                .withMessageContaining("serviceName cannot be null or empty");
    }

}
