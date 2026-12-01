package io.arconia.observation.ai.provider;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.audio.transcription.AudioTranscriptionOptions;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.embedding.EmbeddingOptions;

/**
 * Reads the request settings that the generic Spring AI options don't have from the options of one model provider.
 * Each method returns nothing by default, so a provider overrides only the settings its options have.
 */
interface ProviderOptionsReader {

    /**
     * Returns the seed of a chat request.
     */
    default @Nullable Integer seed(ChatOptions options) {
        return null;
    }

    /**
     * Returns the number of candidate completions a chat request asks for.
     */
    default @Nullable Integer choiceCount(ChatOptions options) {
        return null;
    }

    /**
     * Whether a chat request asks for JSON output, with or without a schema.
     */
    default boolean requestsJsonOutput(ChatOptions options) {
        return false;
    }

    /**
     * Whether a chat request asks for speech output.
     */
    default boolean requestsSpeechOutput(ChatOptions options) {
        return false;
    }

    /**
     * Returns the encoding formats of an embedding request.
     */
    default List<String> encodingFormats(EmbeddingOptions options) {
        return List.of();
    }

    /**
     * Returns the temperature of a transcription request.
     */
    default @Nullable Double temperature(AudioTranscriptionOptions options) {
        return null;
    }

}
