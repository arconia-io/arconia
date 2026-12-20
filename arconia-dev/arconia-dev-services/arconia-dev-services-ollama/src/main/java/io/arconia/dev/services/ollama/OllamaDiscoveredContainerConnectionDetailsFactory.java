package io.arconia.dev.services.ollama;

import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link OllamaConnectionDetails} for an Ollama dev service running in a
 * container discovered from another application, to connect to it with the Spring AI
 * Ollama client.
 */
class OllamaDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<OllamaConnectionDetails> {

    OllamaDiscoveredContainerConnectionDetailsFactory() {
        super(OllamaDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected OllamaConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        String baseUrl = endpoint(container);
        return () -> baseUrl;
    }

    /**
     * The endpoint of the Ollama service running in the given container.
     */
    static String endpoint(DiscoveredContainer container) {
        return "http://%s:%d".formatted(container.getHost(), container.getMappedPort(ArconiaOllamaContainer.OLLAMA_PORT));
    }

}
