package io.arconia.dev.ui.server.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiIcons}.
 */
class DevUiIconsTests {

    private final DevUiIcons icons = new DevUiIcons(DevUiImportMap.load());

    @Test
    void iconsAreServedFromTheIconLibrary() {
        assertThat(icons.path("/app/a/dev")).matches("/app/a/dev/_static/lucide-static/[^/]+/icons/");
    }

    @Test
    void iconIsServedAtItsPath() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        DevUiStaticResources.write(icons.path("") + "container.svg", new MockHttpServletRequest("GET", "/"), response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).isEqualTo("image/svg+xml");
    }

    @Test
    void iconOfTheIconSetExists() {
        assertThat(icons.has("container")).isTrue();
        assertThat(icons.has(DevUiIcons.FALLBACK)).isTrue();
    }

    @Test
    void iconThatIsNotInTheIconSetDoesNotExist() {
        assertThat(icons.has("no-such-icon")).isFalse();
    }

}
