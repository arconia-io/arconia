package io.arconia.dev.services.api.registration;

import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * A link exposed by a dev service, such as a management console or an administration API.
 *
 * @param label the human-readable label of the link (e.g. {@code Grafana}, {@code Prometheus})
 * @param url the URL the link points to, which is an HTTP or HTTPS URL
 */
@Incubating
public record DevServiceLink(String label, String url) {

    public DevServiceLink {
        Assert.hasText(label, "label cannot be null or empty");
        Assert.hasText(url, "url cannot be null or empty");
        Assert.isTrue(HttpUrls.isHttpUrl(url), () -> "url '%s' of the link '%s' must be an HTTP or HTTPS URL".formatted(url, label));
    }

}
