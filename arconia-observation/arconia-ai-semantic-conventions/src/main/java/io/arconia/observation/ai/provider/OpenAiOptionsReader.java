package io.arconia.observation.ai.provider;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.audio.transcription.AudioTranscriptionOptions;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.openai.OpenAiAudioTranscriptionOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;

/**
 * Reads the options of the OpenAI models, for both the Chat Completions API and the Responses API.
 */
final class OpenAiOptionsReader implements ProviderOptionsReader {

    private static final String AUDIO_MODALITY = "audio";

    @Override
    public @Nullable Integer seed(ChatOptions options) {
        return options instanceof OpenAiChatOptions openAiOptions ? openAiOptions.getSeed() : null;
    }

    @Override
    public @Nullable Integer choiceCount(ChatOptions options) {
        return options instanceof OpenAiChatOptions openAiOptions ? openAiOptions.getN() : null;
    }

    @Override
    public boolean requestsJsonOutput(ChatOptions options) {
        OpenAiChatModel.ResponseFormat responseFormat = switch (options) {
            case OpenAiChatOptions openAiOptions -> openAiOptions.getResponseFormat();
            case OpenAiResponsesChatOptions responsesOptions -> responsesOptions.getResponseFormat();
            default -> null;
        };
        return responseFormat != null && responseFormat.getType() != OpenAiChatModel.ResponseFormat.Type.TEXT;
    }

    @Override
    public boolean requestsSpeechOutput(ChatOptions options) {
        return options instanceof OpenAiChatOptions openAiOptions && openAiOptions.getOutputModalities() != null
                && openAiOptions.getOutputModalities().contains(AUDIO_MODALITY);
    }

    @Override
    public List<String> encodingFormats(EmbeddingOptions options) {
        if (options instanceof OpenAiEmbeddingOptions openAiOptions && openAiOptions.getEncodingFormat() != null) {
            return List.of(openAiOptions.getEncodingFormat().getValue());
        }
        return List.of();
    }

    /**
     * Returns the temperature, converted through its decimal form so that a value like {@code 0.2f} is reported
     * as {@code 0.2}, not as {@code 0.20000000298023224}.
     */
    @Override
    public @Nullable Double temperature(AudioTranscriptionOptions options) {
        if (options instanceof OpenAiAudioTranscriptionOptions openAiOptions && openAiOptions.getTemperature() != null) {
            return Double.valueOf(openAiOptions.getTemperature().toString());
        }
        return null;
    }

}
