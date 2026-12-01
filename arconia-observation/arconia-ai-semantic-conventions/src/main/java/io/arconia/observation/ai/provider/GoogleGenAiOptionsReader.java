package io.arconia.observation.ai.provider;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.util.MimeTypeUtils;

/**
 * Reads the options of the Google GenAI models.
 */
final class GoogleGenAiOptionsReader implements ProviderOptionsReader {

    @Override
    public @Nullable Integer choiceCount(ChatOptions options) {
        return options instanceof GoogleGenAiChatOptions googleOptions ? googleOptions.getCandidateCount() : null;
    }

    @Override
    public boolean requestsJsonOutput(ChatOptions options) {
        return options instanceof GoogleGenAiChatOptions googleOptions
                && MimeTypeUtils.APPLICATION_JSON_VALUE.equals(googleOptions.getResponseMimeType());
    }

}
