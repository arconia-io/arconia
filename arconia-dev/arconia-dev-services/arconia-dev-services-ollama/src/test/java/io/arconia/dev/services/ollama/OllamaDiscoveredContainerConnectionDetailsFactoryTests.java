package io.arconia.dev.services.ollama;

import org.junit.jupiter.api.Test;
import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;

import static io.arconia.dev.services.ollama.OllamaDiscoveredContainers.discoveredContainer;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OllamaDiscoveredContainerConnectionDetailsFactory}.
 */
class OllamaDiscoveredContainerConnectionDetailsFactoryTests {

    private final OllamaDiscoveredContainerConnectionDetailsFactory factory = new OllamaDiscoveredContainerConnectionDetailsFactory();

    @Test
    void connectionDetailsUseTheEndpointOfTheContainer() {
        OllamaConnectionDetails connectionDetails = factory.getConnectionDetails(discoveredContainer(new OllamaDevServicesProperties()));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getBaseUrl()).isEqualTo("http://docker.host:49152");
    }

}
