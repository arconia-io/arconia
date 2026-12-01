package io.arconia.observation.ai.provider;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.audio.transcription.AudioTranscriptionResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;

/**
 * Reads the token usage that the generic Spring AI usage doesn't have from the usage reported by one model provider.
 * Each method returns nothing by default, so a provider overrides only what its usage has.
 */
interface ProviderUsageReader {

    /**
     * Returns the number of output tokens used for reasoning.
     */
    default @Nullable Long reasoningOutputTokens(Usage usage) {
        return null;
    }

    /**
     * Returns the number of reasoning tokens the provider leaves out of the output tokens of the usage.
     */
    default @Nullable Long reasoningTokensNotInOutputTokens(Usage usage) {
        return null;
    }

    /**
     * Returns the token usage of a transcription, when the provider reports it only in its own response metadata.
     */
    default @Nullable Usage transcriptionUsage(AudioTranscriptionResponseMetadata metadata) {
        return null;
    }

}
