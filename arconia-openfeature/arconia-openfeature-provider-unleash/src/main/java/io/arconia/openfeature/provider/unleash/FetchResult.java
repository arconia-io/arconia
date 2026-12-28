package io.arconia.openfeature.provider.unleash;

import org.jspecify.annotations.Nullable;

/**
 * Outcome of asking Unleash for the feature flags.
 */
sealed interface FetchResult {

    /**
     * Unleash returned the feature flags, as JSON, with the tag identifying this version of them.
     */
    record Updated(String features, @Nullable String etag) implements FetchResult {}

    /**
     * The feature flags haven't changed since the last time they were fetched.
     */
    record NotModified() implements FetchResult {}

    /**
     * Unleash couldn't be reached, with no HTTP status, or answered with an error status.
     */
    record Failed(String reason, int status) implements FetchResult {

        static final int NO_STATUS = 0;

        /**
         * In place of a status, when Unleash returned more feature flags than the provider
         * accepts.
         */
        static final int TOO_LARGE = -1;

        /**
         * Whether Unleash rejected the API token, which trying again won't fix.
         */
        boolean tokenRejected() {
            return status == 401 || status == 403;
        }

    }

}
