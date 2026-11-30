package io.arconia.dev.ui.api;

import java.net.URI;
import java.net.URISyntaxException;

import org.springframework.util.Assert;

/**
 * The rules for the URLs the Dev UI links to.
 */
final class Urls {

    private Urls() {}

    /**
     * Validates the target of a link and returns it: an HTTP or HTTPS URL, or a path of the
     * application itself that starts with a slash.
     */
    static String validateLink(String url, String label) {
        Assert.hasText(url, () -> "url of the link '%s' cannot be null or empty".formatted(label));
        Assert.isTrue(isHttpUrl(url) || isApplicationPath(url),
                () -> "url '%s' of the link '%s' must be an HTTP or HTTPS URL, or a path that starts with a slash".formatted(url, label));
        return url;
    }

    static boolean isHttpUrl(String url) {
        try {
            URI uri = new URI(url);
            String scheme = uri.getScheme();
            return uri.getHost() != null && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
        } catch (URISyntaxException ex) {
            return false;
        }
    }

    private static boolean isApplicationPath(String url) {
        return url.startsWith("/") && !url.startsWith("//") && !url.contains("\\");
    }

}
