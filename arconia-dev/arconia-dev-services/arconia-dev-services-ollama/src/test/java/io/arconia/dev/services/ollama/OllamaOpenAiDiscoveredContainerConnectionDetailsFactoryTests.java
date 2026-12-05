package io.arconia.dev.services.ollama;

import org.junit.jupiter.api.Test;
import org.springframework.ai.model.openai.autoconfigure.OpenAiConnectionDetails;

import static io.arconia.dev.services.ollama.OllamaDiscoveredContainers.discoveredContainer;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OllamaOpenAiDiscoveredContainerConnectionDetailsFactory}.
 */
class OllamaOpenAiDiscoveredContainerConnectionDetailsFactoryTests {

    private final OllamaOpenAiDiscoveredContainerConnectionDetailsFactory factory = new OllamaOpenAiDiscoveredContainerConnectionDetailsFactory();

    @Test
    void connectionDetailsUseTheOpenAiCompatibleApiOfTheContainer() {
        OpenAiConnectionDetails connectionDetails = factory.getConnectionDetails(discoveredContainer(new OllamaDevServicesProperties()));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getBaseUrl()).isEqualTo("http://docker.host:49152/v1");
        assertThat(connectionDetails.getApiKey()).isEqualTo("ollama");
    }

    @Test
    void connectionDetailsNotProvidedWhenOpenAiCompatibilityIsDisabled() {
        var properties = new OllamaDevServicesProperties();
        properties.getOpenaiCompatibility().setEnabled(false);

        assertThat(factory.getConnectionDetails(discoveredContainer(properties))).isNull();
    }

}
