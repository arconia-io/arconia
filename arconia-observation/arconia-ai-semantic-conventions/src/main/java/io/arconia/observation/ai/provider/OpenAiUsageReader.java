package io.arconia.observation.ai.provider;

import com.openai.core.JsonField;
import com.openai.models.audio.transcriptions.Transcription;
import com.openai.models.audio.transcriptions.TranscriptionDiarized;
import com.openai.models.completions.CompletionUsage;
import com.openai.models.decisions.Decision;
import com.openai.models.responses.ResponseUsage;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.audio.transcription.AudioTranscriptionResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.openai.metadata.OpenAiAudioTranscriptionResponseMetadata;

/**
 * Reads the usage of the OpenAI models from the usage objects of the OpenAI Java SDK, which Spring AI keeps as the
 * native usage. The fields are read only when they're in the response with the expected type, so that a compatible
 * server leaving them out or changing them can't make the observation fail.
 */
final class OpenAiUsageReader implements ProviderUsageReader {

    @Override
    public @Nullable Long reasoningOutputTokens(Usage usage) {
        return switch (usage.getNativeUsage()) {
            case CompletionUsage completionUsage -> completionUsage._completionTokensDetails().asKnown()
                    .flatMap(details -> details._reasoningTokens().asKnown())
                    .orElse(null);
            case ResponseUsage responseUsage -> responseUsage._outputTokensDetails().asKnown()
                    .flatMap(details -> details._reasoningTokens().asKnown())
                    .orElse(null);
            case Decision.Usage decisionUsage -> decisionUsage._outputTokensDetails().asKnown()
                    .flatMap(details -> details._reasoningTokens().asKnown())
                    .orElse(null);
            case null, default -> null;
        };
    }

    /**
     * Returns the token usage of the models reporting it in tokens, such as {@code gpt-4o-transcribe}. Whisper
     * reports the duration of the audio instead, which isn't a token count.
     */
    @Override
    public @Nullable Usage transcriptionUsage(AudioTranscriptionResponseMetadata metadata) {
        if (!(metadata instanceof OpenAiAudioTranscriptionResponseMetadata openAiMetadata)) {
            return null;
        }
        return switch (openAiMetadata.getNativeUsage()) {
            case Transcription.Usage transcriptionUsage -> transcriptionUsage.tokens()
                    .map(tokens -> usage(tokens._inputTokens(), tokens._outputTokens(), tokens._totalTokens(), transcriptionUsage))
                    .orElse(null);
            case TranscriptionDiarized.Usage diarizedUsage -> diarizedUsage.tokens()
                    .map(tokens -> usage(tokens._inputTokens(), tokens._outputTokens(), tokens._totalTokens(), diarizedUsage))
                    .orElse(null);
            case null, default -> null;
        };
    }

    /**
     * Returns the usage when the response has the input and output token counts, computing the total when it's
     * missing.
     */
    private static @Nullable Usage usage(JsonField<Long> inputTokens, JsonField<Long> outputTokens,
            JsonField<Long> totalTokens, Object nativeUsage) {
        Long input = inputTokens.asKnown().orElse(null);
        Long output = outputTokens.asKnown().orElse(null);
        if (input == null || output == null) {
            return null;
        }
        long total = totalTokens.asKnown().orElse(input + output);
        return new DefaultUsage(ProviderReads.toInt(input), ProviderReads.toInt(output), ProviderReads.toInt(total),
                nativeUsage);
    }

}
