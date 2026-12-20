package io.arconia.dev.services.ollama;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.model.openai.autoconfigure.OpenAiConnectionDetails;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;
import io.arconia.dev.services.ollama.OllamaOpenAiDevServicesAutoConfiguration.OllamaOpenAiConnectionDetails;

/**
 * Provides the {@link OpenAiConnectionDetails} for an Ollama dev service running in a
 * container discovered from another application, to connect the Spring AI OpenAI client to
 * the OpenAI-compatible API of Ollama. None are provided when the OpenAI compatibility of
 * the dev service is switched off.
 */
class OllamaOpenAiDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<OpenAiConnectionDetails> {

    OllamaOpenAiDiscoveredContainerConnectionDetailsFactory() {
        super(OllamaDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected @Nullable OpenAiConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        if (!container.getProperties(OllamaDevServicesProperties.class).getOpenaiCompatibility().isEnabled()) {
            return null;
        }
        String baseUrl = OllamaOpenAiDevServicesAutoConfiguration.openAiBaseUrl(OllamaDiscoveredContainerConnectionDetailsFactory.endpoint(container));
        return new OllamaOpenAiConnectionDetails(() -> baseUrl);
    }

}
