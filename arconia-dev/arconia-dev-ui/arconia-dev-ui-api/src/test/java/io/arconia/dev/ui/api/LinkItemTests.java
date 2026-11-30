package io.arconia.dev.ui.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link LinkItem}.
 */
class LinkItemTests {

    /**
     * The rules for the URL are tested with {@link Urls}.
     */
    @Test
    void urlMustBeHttpUrlOrPathOfTheApplication() {
        assertThat(LinkItem.of("Grafana", "http://localhost:3000").getUrl()).isEqualTo("http://localhost:3000");
        assertThat(LinkItem.of("Console", "/h2-console").getUrl()).isEqualTo("/h2-console");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LinkItem.of("Grafana", "javascript:alert(1)"))
                .withMessage("url 'javascript:alert(1)' of the link 'Grafana' must be an HTTP or HTTPS URL, or a path that starts with a slash");
    }

    @Test
    void linkHasNoIconOfItsOwnUnlessItIsGivenOne() {
        assertThat(LinkItem.of("Grafana", "http://localhost:3000").getIcon()).isNull();
        assertThat(LinkItem.of("Grafana", "http://localhost:3000", "chart-spline").getIcon()).isEqualTo("chart-spline");
        assertThat(LinkItem.of("Grafana", "http://localhost:3000", "chart-spline"))
                .isEqualTo(LinkItem.of("Grafana", "http://localhost:3000", "chart-spline"))
                .isNotEqualTo(LinkItem.of("Grafana", "http://localhost:3000"));
    }

    /**
     * An icon often comes from the running application, where a missing one
     * is {@code null} or an empty text.
     */
    @Test
    void iconThatIsNotThereIsNoIcon() {
        assertThat(LinkItem.of("Grafana", "http://localhost:3000", " ").getIcon()).isNull();
        assertThat(LinkItem.of("Grafana", "http://localhost:3000", null)).isEqualTo(LinkItem.of("Grafana", "http://localhost:3000"));
    }

    @Test
    void whenIconIsInvalidThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LinkItem.of("Grafana", "http://localhost:3000", "Chart Spline"))
                .withMessage("icon 'Chart Spline' can only contain lowercase letters, digits, and single hyphens between them");
    }

    @Test
    void whenLabelIsEmptyThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> LinkItem.of("", "http://localhost:3000"))
                .withMessage("label cannot be null or empty");
    }

}
