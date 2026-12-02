package io.arconia.observation.ai.provider;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.audio.transcription.AudioTranscriptionOptions;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.util.ClassUtils;

import io.arconia.core.annotations.Incubating;

/**
 * Reads the request settings that the semantic conventions define for every provider, but that the generic Spring AI
 * options don't have, from the options of the provider that handles the request. Attributes that belong to a single
 * provider, under its own namespace, aren't read here.
 * <p>
 * The supported providers are:
 * <table>
 * <caption>Settings read from the options of each provider</caption>
 * <tr><th>Setting</th><th>OpenTelemetry attribute</th><th>Providers</th></tr>
 * <tr><td>{@link #seed}</td><td>{@code gen_ai.request.seed}</td><td>OpenAI, Mistral AI, Ollama</td></tr>
 * <tr><td>{@link #choiceCount}</td><td>{@code gen_ai.request.choice.count}</td><td>OpenAI, Mistral AI, Google GenAI</td></tr>
 * <tr><td>{@link #requestsJsonOutput}</td><td>{@code gen_ai.output.type}</td><td>OpenAI, Mistral AI, Google GenAI</td></tr>
 * <tr><td>{@link #requestsSpeechOutput}</td><td>{@code gen_ai.output.type}</td><td>OpenAI</td></tr>
 * <tr><td>{@link #encodingFormats}</td><td>{@code gen_ai.request.encoding_formats}</td><td>OpenAI, Mistral AI</td></tr>
 * <tr><td>{@link #temperature}</td><td>{@code gen_ai.request.temperature}</td><td>OpenAI</td></tr>
 * </table>
 * <p>
 * The Spring AI modules of the providers are optional: the options of a provider are read only when its module is on
 * the classpath, and nothing is read otherwise.
 */
@Incubating
public final class AiProviderOptions {

    private static final List<ProviderOptionsReader> READERS = readers();

    private AiProviderOptions() {}

    /**
     * Returns the seed of a chat request, or null when the provider options don't have one.
     */
    public static @Nullable Integer seed(@Nullable ChatOptions options) {
        return options != null ? first(reader -> reader.seed(options)) : null;
    }

    /**
     * Returns the number of candidate completions a chat request asks for, or null when the provider options don't
     * have one.
     */
    public static @Nullable Integer choiceCount(@Nullable ChatOptions options) {
        return options != null ? first(reader -> reader.choiceCount(options)) : null;
    }

    /**
     * Whether a chat request asks for JSON output through the provider options, with or without a schema.
     */
    public static boolean requestsJsonOutput(@Nullable ChatOptions options) {
        return options != null && READERS.stream()
                .anyMatch(reader -> Boolean.TRUE.equals(ProviderReads.read(reader, r -> r.requestsJsonOutput(options))));
    }

    /**
     * Whether a chat request asks for speech output through the provider options.
     */
    public static boolean requestsSpeechOutput(@Nullable ChatOptions options) {
        return options != null && READERS.stream()
                .anyMatch(reader -> Boolean.TRUE.equals(ProviderReads.read(reader, r -> r.requestsSpeechOutput(options))));
    }

    /**
     * Returns the encoding formats of an embedding request, or an empty list when the provider options don't have any.
     */
    public static List<String> encodingFormats(@Nullable EmbeddingOptions options) {
        if (options == null) {
            return List.of();
        }
        List<String> encodingFormats = first(reader -> {
            List<String> formats = reader.encodingFormats(options);
            return formats.isEmpty() ? null : formats;
        });
        return encodingFormats != null ? encodingFormats : List.of();
    }

    /**
     * Returns the temperature of a transcription request, or null when the provider options don't have one.
     */
    public static @Nullable Double temperature(@Nullable AudioTranscriptionOptions options) {
        return options != null ? first(reader -> reader.temperature(options)) : null;
    }

    private static <T> @Nullable T first(Function<ProviderOptionsReader, @Nullable T> setting) {
        return READERS.stream()
                .map(reader -> ProviderReads.read(reader, setting))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    /**
     * Returns the readers of the providers whose Spring AI module is on the classpath. A reader refers to the classes
     * of its provider, so it's only loaded after checking they're there.
     */
    private static List<ProviderOptionsReader> readers() {
        ClassLoader classLoader = AiProviderOptions.class.getClassLoader();
        List<ProviderOptionsReader> readers = new ArrayList<>();
        if (ClassUtils.isPresent("org.springframework.ai.google.genai.GoogleGenAiChatOptions", classLoader)) {
            readers.add(new GoogleGenAiOptionsReader());
        }
        if (ClassUtils.isPresent("org.springframework.ai.mistralai.MistralAiChatOptions", classLoader)) {
            readers.add(new MistralAiOptionsReader());
        }
        if (ClassUtils.isPresent("org.springframework.ai.ollama.api.OllamaChatOptions", classLoader)) {
            readers.add(new OllamaOptionsReader());
        }
        if (ClassUtils.isPresent("org.springframework.ai.openai.OpenAiChatOptions", classLoader)) {
            readers.add(new OpenAiOptionsReader());
        }
        return List.copyOf(readers);
    }

}
