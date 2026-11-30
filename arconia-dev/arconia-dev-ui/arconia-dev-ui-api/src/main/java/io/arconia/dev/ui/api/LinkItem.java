package io.arconia.dev.ui.api;

import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * An item of a {@link Card} that links to a page outside the Dev UI,
 * such as the console of a service or an endpoint of the application.
 */
@Incubating
public final class LinkItem implements CardItem {

    private final String label;

    private final String url;

    @Nullable
    private final String icon;

    private LinkItem(String label, String url, @Nullable String givenIcon) {
        Assert.hasText(label, "label cannot be null or empty");
        this.label = label;
        this.url = Urls.validateLink(url, label);
        this.icon = Names.validateOptional(givenIcon, "icon");
    }

    /**
     * Creates a link.
     *
     * @param label the label of the link (e.g. {@code Grafana})
     * @param url the target of the link: an HTTP or HTTPS URL, or a path of the application
     *            itself that starts with a slash (e.g. {@code /swagger-ui.html}), which is
     *            relative to its context path
     */
    public static LinkItem of(String label, String url) {
        return new LinkItem(label, url, null);
    }

    /**
     * Creates a link with its own icon, shown before its label in place of the default link
     * icon. A {@code null} or blank icon gives the default link icon.
     *
     * @param label the label of the link (e.g. {@code Grafana})
     * @param url the target of the link: an HTTP or HTTPS URL, or a path of the application
     *            itself that starts with a slash
     * @param icon the name of the icon, from the <a href="https://lucide.dev/icons">Lucide</a>
     *             icon set (e.g. {@code chart-spline})
     */
    public static LinkItem of(String label, String url, @Nullable String icon) {
        return new LinkItem(label, url, icon);
    }

    /**
     * The label of the link (e.g. {@code Grafana}).
     */
    @Override
    public String getLabel() {
        return label;
    }

    /**
     * The target of the link: an HTTP or HTTPS URL, or a path of the application itself that
     * starts with a slash.
     */
    public String getUrl() {
        return url;
    }

    /**
     * The name of the icon shown before the label, if the link has its own.
     */
    @Nullable
    public String getIcon() {
        return icon;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LinkItem item && this.label.equals(item.label) && this.url.equals(item.url)
                && Objects.equals(this.icon, item.icon);
    }

    @Override
    public int hashCode() {
        return Objects.hash(label, url, icon);
    }

    @Override
    public String toString() {
        return "LinkItem[label=%s, url=%s, icon=%s]".formatted(label, url, icon);
    }

}
