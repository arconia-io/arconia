package io.arconia.dev.services.api;

import org.junit.jupiter.api.Test;

import io.arconia.dev.services.api.registration.DevServiceLink;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link DevServiceLink}.
 */
class DevServiceLinkTests {

    @Test
    void whenLabelIsEmptyThenThrow() {
        assertThatThrownBy(() -> new DevServiceLink("", "http://localhost:3000"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("label cannot be null or empty");
    }

    @Test
    void whenUrlIsEmptyThenThrow() {
        assertThatThrownBy(() -> new DevServiceLink("Grafana", ""))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("url cannot be null or empty");
    }

    @Test
    void whenUrlIsNotAnHttpUrlThenThrow() {
        assertThatThrownBy(() -> new DevServiceLink("Redis", "redis://localhost:6379"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("url 'redis://localhost:6379' of the link 'Redis' must be an HTTP or HTTPS URL");
        assertThatThrownBy(() -> new DevServiceLink("Console", "http://localhost:8080console"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be an HTTP or HTTPS URL");
        assertThatThrownBy(() -> new DevServiceLink("Console", "/console"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("must be an HTTP or HTTPS URL");
    }

    @Test
    void whenUrlIsAnHttpsUrlThenCreate() {
        assertThat(new DevServiceLink("Grafana", "https://localhost:3000/dashboards").url()).isEqualTo("https://localhost:3000/dashboards");
    }

    @Test
    void whenAllFieldsAreValidThenCreate() {
        var link = new DevServiceLink("Grafana", "http://localhost:3000");

        assertThat(link.label()).isEqualTo("Grafana");
        assertThat(link.url()).isEqualTo("http://localhost:3000");
    }

}
