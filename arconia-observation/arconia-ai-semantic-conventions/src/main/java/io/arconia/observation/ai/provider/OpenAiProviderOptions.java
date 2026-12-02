package io.arconia.observation.ai.provider;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;
import org.springframework.util.ClassUtils;

import io.arconia.core.annotations.Incubating;

/**
 * Reads the request settings that belong to OpenAI only, which the semantic conventions record under the
 * {@code openai} namespace, from the options of the OpenAI chat models. The settings that the conventions define for
 * every provider are read by {@link AiProviderOptions} instead.
 * <table>
 * <caption>Settings read from the OpenAI options</caption>
 * <tr><th>Setting</th><th>OpenTelemetry attribute</th></tr>
 * <tr><td>{@link #apiType}</td><td>{@code openai.api.type}</td></tr>
 * <tr><td>{@link #serviceTier}</td><td>{@code openai.request.service_tier}</td></tr>
 * </table>
 * <p>
 * The Spring AI OpenAI module is optional: the options are read only when it's on the classpath, and nothing is read
 * otherwise.
 */
@Incubating
public final class OpenAiProviderOptions {

    /**
     * The API type of a request to the Chat Completions API.
     */
    public static final String CHAT_COMPLETIONS = "chat_completions";

    /**
     * The API type of a request to the Responses API.
     */
    public static final String RESPONSES = "responses";

    private static final boolean OPENAI_PRESENT = ClassUtils.isPresent("org.springframework.ai.openai.OpenAiChatOptions",
            OpenAiProviderOptions.class.getClassLoader());

    private OpenAiProviderOptions() {}

    /**
     * Returns the OpenAI API a chat request goes to, {@link #CHAT_COMPLETIONS} or {@link #RESPONSES}, or null when the
     * request doesn't go to OpenAI.
     */
    public static @Nullable String apiType(@Nullable ChatOptions options) {
        return OPENAI_PRESENT && options != null ? ProviderReads.read(options, Reader::apiType) : null;
    }

    /**
     * Returns the service tier a chat request asks for, or null when the request doesn't go to OpenAI or doesn't ask
     * for one.
     */
    public static @Nullable String serviceTier(@Nullable ChatOptions options) {
        return OPENAI_PRESENT && options != null ? ProviderReads.read(options, Reader::serviceTier) : null;
    }

    /**
     * Reads the OpenAI options. It refers to the classes of the Spring AI OpenAI module, so it's only loaded after
     * checking they're there.
     */
    private static final class Reader {

        static @Nullable String apiType(ChatOptions options) {
            return switch (options) {
                case OpenAiChatOptions ignored -> CHAT_COMPLETIONS;
                case OpenAiResponsesChatOptions ignored -> RESPONSES;
                default -> null;
            };
        }

        static @Nullable String serviceTier(ChatOptions options) {
            return switch (options) {
                case OpenAiChatOptions openAiOptions -> openAiOptions.getServiceTier();
                case OpenAiResponsesChatOptions responsesOptions -> responsesOptions.getServiceTier();
                default -> null;
            };
        }

    }

}
