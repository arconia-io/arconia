package io.arconia.dev.ui.server.frontend;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.logging.LoggingSystem;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * Frontend tests of the Loggers page, where the developer changes the level of a logger of the
 * running application, here the logger of the tests themselves.
 */
class LoggersPageFrontendIT extends BaseFrontendIT {

    private static final String LOGGER = "io.arconia.dev.ui.server.frontend.Shop";

    @AfterEach
    void resetLevel() {
        LoggingSystem.get(getClass().getClassLoader()).setLogLevel(LOGGER, null);
    }

    @Test
    void levelOfALoggerIsChangedWhileTheApplicationRuns(Page page) {
        Assertions.assertThat(LoggerFactory.getLogger(LOGGER).isTraceEnabled()).isFalse();
        page.navigate(pageUrl("loggers") + "?filter=" + LOGGER);
        assertThat(page.locator("arconia-table-page .count")).containsText("1 of ");
        assertThat(level(page)).hasText("Inherited");

        level(page).click();
        page.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName("TRACE").setExact(true)).click();

        // The level the logger now logs at, and its configured level.
        assertThat(page.locator("vaadin-grid vaadin-grid-cell-content:visible", new Page.LocatorOptions().setHasText("TRACE"))).hasCount(2);
        assertThat(level(page)).hasText("TRACE");
        Assertions.assertThat(LoggerFactory.getLogger(LOGGER).isTraceEnabled()).isTrue();
    }

    private static Locator level(Page page) {
        return page.getByRole(AriaRole.COMBOBOX, new Page.GetByRoleOptions().setName("Configured level of " + LOGGER));
    }

}
