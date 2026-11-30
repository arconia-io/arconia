package io.arconia.dev.ui.api;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link Urls}.
 */
class UrlsTests {

    @ParameterizedTest
    @ValueSource(strings = { "http://localhost:3000", "https://localhost:3000/dashboards?orgId=1", "HTTP://127.0.0.1" })
    void linkCanBeHttpOrHttpsUrl(String url) {
        assertThat(Urls.validateLink(url, "Grafana")).isEqualTo(url);
    }

    @ParameterizedTest
    @ValueSource(strings = { "/swagger-ui.html", "/h2-console", "/actuator/health?details=true" })
    void linkCanBePathOfTheApplication(String url) {
        assertThat(Urls.validateLink(url, "Console")).isEqualTo(url);
    }

    /**
     * Browsers read a path that starts with {@code //} or {@code /\} as the address of
     * another website, so neither is a path of the application.
     */
    @ParameterizedTest
    @ValueSource(strings = { "javascript:alert(1)", "file:///etc/passwd", "localhost:3000", "relative", "//evil.example.com",
            "/\\evil.example.com", "/console\\..\\admin", "http://", "http://local host" })
    void whenLinkIsNeitherHttpUrlNorPathOfTheApplicationThenThrow(String url) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Urls.validateLink(url, "Grafana"))
                .withMessage("url '%s' of the link 'Grafana' must be an HTTP or HTTPS URL, or a path that starts with a slash", url);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void whenLinkIsMissingThenThrow(String url) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Urls.validateLink(url, "Grafana"))
                .withMessage("url of the link 'Grafana' cannot be null or empty");
    }

    @ParameterizedTest
    @ValueSource(strings = { "https://docs.spring.io/spring-boot/", "http://localhost:8080" })
    void urlWithHttpSchemeAndHostIsHttpUrl(String url) {
        assertThat(Urls.isHttpUrl(url)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "/docs", "//docs.spring.io", "docs.spring.io", "http://", "ftp://example.com", "javascript:alert(1)",
            "http://local host" })
    void anythingElseIsNoHttpUrl(String url) {
        assertThat(Urls.isHttpUrl(url)).isFalse();
    }

}
