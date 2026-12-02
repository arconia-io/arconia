package io.arconia.observation.ai.provider;

import java.util.function.Function;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Helpers for reading the data of the model providers within an observation, which must never fail the model call
 * it observes.
 */
final class ProviderReads {

    private static final Logger logger = LoggerFactory.getLogger(ProviderReads.class);

    private ProviderReads() {}

    /**
     * Reads a value with the given reader, returning null when the reading fails. A provider can return data the
     * reader doesn't expect, such as an OpenAI-compatible server leaving out or changing a field, and its library can
     * be older than the one the reader is built against, missing a class the reader refers to.
     */
    static <R, T> @Nullable T read(R reader, Function<R, @Nullable T> value) {
        try {
            return value.apply(reader);
        } catch (RuntimeException | LinkageError ex) {
            logger.debug("Failed to read the provider data with {}, so it's left out of the telemetry",
                    reader.getClass().getSimpleName(), ex);
            return null;
        }
    }

    /**
     * Converts a token count to an int, capping it at the largest int instead of failing on overflow.
     */
    static int toInt(long tokens) {
        return Math.clamp(tokens, 0, Integer.MAX_VALUE);
    }

}
