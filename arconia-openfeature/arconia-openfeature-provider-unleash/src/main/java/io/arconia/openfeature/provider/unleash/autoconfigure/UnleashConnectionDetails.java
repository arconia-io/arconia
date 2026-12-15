package io.arconia.openfeature.provider.unleash.autoconfigure;

import java.net.URI;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.service.connection.ConnectionDetails;

/**
 * Connection details to establish a connection to Unleash.
 */
public interface UnleashConnectionDetails extends ConnectionDetails {

    /**
     * URL of the Unleash API, ending in {@code /api}.
     */
    URI getUrl();

    /**
     * Token for the client API of Unleash, if it requires one.
     */
    @Nullable
    default String getApiToken() {
        return null;
    }

}
