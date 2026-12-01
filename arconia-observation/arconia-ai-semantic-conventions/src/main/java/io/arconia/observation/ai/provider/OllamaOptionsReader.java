package io.arconia.observation.ai.provider;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.ollama.api.OllamaChatOptions;

/**
 * Reads the options of the Ollama models. The JSON output Ollama supports is already covered by the generic
 * options, which report its {@code json} format as the output schema.
 */
final class OllamaOptionsReader implements ProviderOptionsReader {

    @Override
    public @Nullable Integer seed(ChatOptions options) {
        return options instanceof OllamaChatOptions ollamaOptions ? ollamaOptions.getSeed() : null;
    }

}
