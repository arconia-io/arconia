package io.arconia.observation.ai.provider;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.google.genai.metadata.GoogleGenAiUsage;

/**
 * Reads the usage of the Google GenAI models. Spring AI reports their thinking tokens only with the extended usage
 * metadata enabled, and leaves them out of the output tokens, like the Gemini API.
 */
final class GoogleGenAiUsageReader implements ProviderUsageReader {

    @Override
    public @Nullable Long reasoningOutputTokens(Usage usage) {
        return thoughtsTokens(usage);
    }

    @Override
    public @Nullable Long reasoningTokensNotInOutputTokens(Usage usage) {
        return thoughtsTokens(usage);
    }

    private static @Nullable Long thoughtsTokens(Usage usage) {
        if (usage instanceof GoogleGenAiUsage googleUsage && googleUsage.getThoughtsTokenCount() != null) {
            return googleUsage.getThoughtsTokenCount().longValue();
        }
        return null;
    }

}
