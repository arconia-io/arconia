package io.arconia.dev.services.api.registration;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * The rule for the URLs a dev service tells about itself, which a developer opens in a
 * browser: HTTP or HTTPS, with a host.
 */
final class HttpUrls {

    private HttpUrls() {}

    static boolean isHttpUrl(String url) {
        try {
            URI uri = new URI(url);
            return uri.getHost() != null && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (URISyntaxException ex) {
            return false;
        }
    }

}
