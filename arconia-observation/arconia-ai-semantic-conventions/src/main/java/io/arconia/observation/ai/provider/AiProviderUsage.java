package io.arconia.observation.ai.provider;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.audio.transcription.AudioTranscriptionResponseMetadata;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.util.ClassUtils;

import io.arconia.core.annotations.Incubating;

/**
 * Reads the token usage that the semantic conventions define for every provider, but that the generic Spring AI usage
 * doesn't have, from the usage reported by the provider that handled the request.
 * <p>
 * The supported providers are:
 * <table>
 * <caption>Token usage read from the usage of each provider</caption>
 * <tr><th>Usage</th><th>OpenTelemetry attribute</th><th>Providers</th></tr>
 * <tr><td>{@link #reasoningOutputTokens}</td><td>{@code gen_ai.usage.reasoning.output_tokens}</td><td>OpenAI (chat and decision),
 * Google GenAI (with the extended usage metadata)</td></tr>
 * <tr><td>{@link #outputTokens}</td><td>{@code gen_ai.usage.output_tokens}</td><td>Google GenAI (with the extended usage
 * metadata), whose output tokens leave out the reasoning tokens</td></tr>
 * <tr><td>{@link #transcriptionUsage}</td><td>{@code gen_ai.usage.input_tokens}, {@code gen_ai.usage.output_tokens}</td>
 * <td>OpenAI (models reporting the usage in tokens)</td></tr>
 * </table>
 * <p>
 * The Spring AI modules of the providers are optional: the usage of a provider is read only when its module is on the
 * classpath, and the generic usage is used otherwise.
 */
@Incubating
public final class AiProviderUsage {

    private static final List<ProviderUsageReader> READERS = readers();

    private AiProviderUsage() {}

    /**
     * Returns the number of output tokens used for reasoning, or null when the provider reports none.
     */
    public static @Nullable Long reasoningOutputTokens(@Nullable Usage usage) {
        if (usage == null) {
            return null;
        }
        Long reasoningTokens = first(reader -> reader.reasoningOutputTokens(usage));
        return reasoningTokens != null && reasoningTokens > 0 ? reasoningTokens : null;
    }

    /**
     * Returns the number of output tokens, including the reasoning tokens, as the conventions require, also for the
     * providers that leave them out.
     */
    public static @Nullable Integer outputTokens(@Nullable Usage usage) {
        if (usage == null || usage.getCompletionTokens() == null) {
            return null;
        }
        Long reasoningTokens = first(reader -> reader.reasoningTokensNotInOutputTokens(usage));
        return reasoningTokens != null ? ProviderReads.toInt(usage.getCompletionTokens() + reasoningTokens)
                : usage.getCompletionTokens();
    }

    /**
     * Returns the token usage of a transcription: the generic usage when the provider reports it there, otherwise the
     * usage the provider reports in its own response metadata, or {@link EmptyUsage} when there's none.
     */
    public static Usage transcriptionUsage(@Nullable AudioTranscriptionResponseMetadata metadata) {
        if (metadata == null) {
            return new EmptyUsage();
        }
        if (!(metadata.getUsage() instanceof EmptyUsage)) {
            return metadata.getUsage();
        }
        Usage usage = first(reader -> reader.transcriptionUsage(metadata));
        return usage != null ? usage : metadata.getUsage();
    }

    private static <T> @Nullable T first(Function<ProviderUsageReader, @Nullable T> value) {
        return READERS.stream()
                .map(reader -> ProviderReads.read(reader, value))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    /**
     * Returns the readers of the providers whose Spring AI module is on the classpath. A reader refers to the classes
     * of its provider, so it's only loaded after checking they're there.
     */
    private static List<ProviderUsageReader> readers() {
        ClassLoader classLoader = AiProviderUsage.class.getClassLoader();
        List<ProviderUsageReader> readers = new ArrayList<>();
        if (ClassUtils.isPresent("org.springframework.ai.google.genai.metadata.GoogleGenAiUsage", classLoader)) {
            readers.add(new GoogleGenAiUsageReader());
        }
        if (ClassUtils.isPresent("org.springframework.ai.openai.metadata.OpenAiAudioTranscriptionResponseMetadata", classLoader)
                && ClassUtils.isPresent("com.openai.models.completions.CompletionUsage", classLoader)) {
            readers.add(new OpenAiUsageReader());
        }
        return List.copyOf(readers);
    }

}
