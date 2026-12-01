package io.arconia.observation.ai.provider;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.mistralai.MistralAiChatOptions;
import org.springframework.ai.mistralai.MistralAiEmbeddingOptions;
import org.springframework.ai.mistralai.api.MistralAiApi.ChatCompletionRequest.ResponseFormat;
import org.springframework.util.StringUtils;

/**
 * Reads the options of the Mistral AI models.
 */
final class MistralAiOptionsReader implements ProviderOptionsReader {

    @Override
    public @Nullable Integer seed(ChatOptions options) {
        return options instanceof MistralAiChatOptions mistralAiOptions ? mistralAiOptions.getRandomSeed() : null;
    }

    @Override
    public @Nullable Integer choiceCount(ChatOptions options) {
        return options instanceof MistralAiChatOptions mistralAiOptions ? mistralAiOptions.getN() : null;
    }

    @Override
    public boolean requestsJsonOutput(ChatOptions options) {
        return options instanceof MistralAiChatOptions mistralAiOptions && mistralAiOptions.getResponseFormat() != null
                && mistralAiOptions.getResponseFormat().getType() != ResponseFormat.Type.TEXT;
    }

    @Override
    public List<String> encodingFormats(EmbeddingOptions options) {
        if (options instanceof MistralAiEmbeddingOptions mistralAiOptions
                && StringUtils.hasText(mistralAiOptions.getEncodingFormat())) {
            return List.of(mistralAiOptions.getEncodingFormat());
        }
        return List.of();
    }

}
