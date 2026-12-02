package io.arconia.observation.opentelemetry.ai.shared;

import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.lang.Contract;

import io.arconia.core.annotations.Internal;

/**
 * Helpers to interpret the token usage reported by a model response.
 */
@Internal
public final class GenAiUsage {

    private GenAiUsage() {}

    /**
     * Whether the provider didn't report the token usage of the response. Spring AI falls back to
     * {@link EmptyUsage} when it didn't, such as for streaming responses without usage, and
     * its zeros must not be recorded as if they were actual counts.
     */
    @Contract("null -> true")
    public static boolean isUnreported(@Nullable Usage usage) {
        return usage == null || usage instanceof EmptyUsage;
    }

    /**
     * Adds the input and output token counts of the usage, when the provider reported it, for the model calls whose
     * Spring AI conventions don't record them.
     */
    public static KeyValues tokenKeyValues(KeyValues keyValues, @Nullable Usage usage) {
        if (isUnreported(usage)) {
            return keyValues;
        }
        if (usage.getPromptTokens() != null) {
            keyValues = keyValues.and(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey(),
                    String.valueOf(usage.getPromptTokens()));
        }
        if (usage.getCompletionTokens() != null) {
            keyValues = keyValues.and(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(),
                    String.valueOf(usage.getCompletionTokens()));
        }
        return keyValues;
    }

}
