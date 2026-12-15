package io.arconia.dev.ui.server.frontend;

import java.util.List;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Frontend tests of {@code arconia-console.js}, the console docked at the bottom of every page,
 * which follows the logs of the application.
 */
class ConsoleFrontendIT extends BaseFrontendIT {

    private static final Logger logger = LoggerFactory.getLogger("com.example.shop.OrderService");

    @Test
    void openConsoleShowsWhatTheApplicationLogs(Page page) {
        page.navigate(pageUrl("overview"));
        consoleButton(page).click();
        assertThat(consoleButton(page)).hasAttribute("aria-expanded", "true");

        logger.info("Order 42 placed");

        Locator line = line(page, "Order 42 placed");
        assertThat(line).isVisible();
        // A logger named after a class is shown with the simple name of the class.
        assertThat(line.locator(".logger")).hasText("OrderService");
        assertThat(line.locator(".level")).hasText("INFO");
    }

    /**
     * Lines that arrive after the level was chosen are filtered by it too.
     */
    @Test
    void levelHidesTheLessSevereLines(Page page) {
        page.navigate(pageUrl("overview"));
        consoleButton(page).click();
        logger.info("Stock checked");
        assertThat(line(page, "Stock checked")).isVisible();

        page.getByRole(AriaRole.COMBOBOX, new Page.GetByRoleOptions().setName("Level")).click();
        page.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName("WARN and above")).click();
        logger.info("Stock checked again");
        logger.warn("Stock running low");

        assertThat(line(page, "Stock running low")).isVisible();
        assertThat(line(page, "Stock checked")).hasCount(2);
        assertThat(line(page, "Stock checked").first()).isHidden();
        assertThat(line(page, "Stock checked").last()).isHidden();
    }

    @Test
    void webAddressInALineIsALink(Page page) {
        page.navigate(pageUrl("overview"));
        consoleButton(page).click();

        logger.info("Order 42 can be tracked at https://shop.example.com/orders/42.");

        Locator link = log(page).getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("https://shop.example.com/orders/42").setExact(true));
        assertThat(link).hasAttribute("href", "https://shop.example.com/orders/42");
        assertThat(link).hasAttribute("target", "_blank");
    }

    /**
     * The Loggers page is one click away from the logs, and the console stays open below that page,
     * so that the logs and the levels are visible together.
     */
    @Test
    void consoleLinksToTheLoggers(Page page) {
        page.navigate(pageUrl("services"));
        consoleButton(page).click();

        page.locator("arconia-console").getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Loggers")).click();

        assertThat(page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName("Loggers").setLevel(1))).isVisible();
        assertThat(log(page)).isVisible();
        // On the Loggers page, the console has no link to it.
        assertThat(page.locator("arconia-console").getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Loggers"))).hasCount(0);
    }

    /**
     * The toolbar starts with the controls that filter the lines, then the line count, then the
     * actions on the logs.
     */
    @Test
    void toolbarHasWhatFiltersTheLinesBeforeWhatActsOnThem(Page page) {
        page.navigate(pageUrl("services"));
        consoleButton(page).click();

        Locator toolbar = page.locator("arconia-console .toolbar");
        assertThat(toolbar.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Clear"))).isVisible();
        await().untilAsserted(() -> {
            double level = toolbar.getByRole(AriaRole.COMBOBOX, new Locator.GetByRoleOptions().setName("Level")).boundingBox().x;
            double filter = toolbar.getByRole(AriaRole.TEXTBOX).boundingBox().x;
            double count = toolbar.locator(".count").boundingBox().x;
            double loggers = toolbar.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Loggers")).boundingBox().x;
            double clear = toolbar.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Clear")).boundingBox().x;
            assertThat(List.of(level, filter, count, loggers, clear)).isSorted();
        });
    }

    /**
     * A line too long for the console continues below its logger, and the filter text is
     * highlighted in the remaining lines.
     */
    @Test
    void longLineIsIndentedWhereItGoesOnAndTheFilterIsMarked(Page page) {
        page.navigate(pageUrl("services"));
        consoleButton(page).click();
        logger.info("Parcel " + "sorted and labelled ".repeat(40));

        Locator line = line(page, "Parcel sorted");
        assertThat(line).isVisible();
        // The line takes several rows, and only its time is at the start of the first one.
        await().untilAsserted(() -> {
            assertThat(line.boundingBox().height).isGreaterThan(2 * line.locator(".time").boundingBox().height);
            assertThat((String) line.evaluate("element => getComputedStyle(element).paddingInlineStart"))
                    .isNotEqualTo("0px");
            assertThat(line.locator(".time").boundingBox().x).isEqualTo(line.boundingBox().x);
        });

        page.locator("arconia-console .toolbar").getByRole(AriaRole.TEXTBOX).fill("labelled");

        await().untilAsserted(() -> assertThat((Integer) page.evaluate("() => CSS.highlights.get('arconia-log-match')?.size ?? 0"))
                .isEqualTo(40));
        page.locator("arconia-console .toolbar").getByRole(AriaRole.TEXTBOX).fill("");
        await().untilAsserted(() -> assertThat((Integer) page.evaluate("() => CSS.highlights.get('arconia-log-match')?.size ?? 0"))
                .isZero());
    }

    /**
     * The console keeps the most recent lines on screen and drops the oldest ones. Their filter
     * highlights are released with them, so that a console left open with a filter doesn't keep
     * growing.
     */
    @Test
    void marksOfTheFilterAreLetGoWithTheLinesThatLeaveTheScreen(Page page) {
        page.navigate(pageUrl("overview"));
        consoleButton(page).click();
        page.locator("arconia-console .toolbar").getByRole(AriaRole.TEXTBOX).fill("zebra");

        for (int batch = 0; batch < 11; batch++) {
            for (int number = 0; number < 500; number++) {
                logger.info("zebra {}-{}", batch, number);
            }
            assertThat(line(page, "zebra " + batch + "-499")).isVisible();
        }

        assertThat(page.locator("arconia-console [role=log] .line:not([hidden])")).hasCount(5000);
        assertThat(page.evaluate("CSS.highlights.get('arconia-log-match').size")).isEqualTo(5000);
    }

    @Test
    void openConsoleStaysOpenAfterAReload(Page page) {
        page.navigate(pageUrl("overview"));
        consoleButton(page).click();
        assertThat(log(page)).isVisible();

        page.reload();

        assertThat(consoleButton(page)).hasAttribute("aria-expanded", "true");
        assertThat(log(page)).isVisible();

        consoleButton(page).click();
        page.reload();

        assertThat(consoleButton(page)).hasAttribute("aria-expanded", "false");
        assertThat(log(page)).hasCount(0);
    }

    private static Locator consoleButton(Page page) {
        return page.locator("arconia-console").getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Logs").setExact(true));
    }

    private static Locator log(Page page) {
        return page.locator("arconia-console").getByRole(AriaRole.LOG);
    }

    private static Locator line(Page page, String text) {
        return log(page).locator(".line", new Locator.LocatorOptions().setHasText(text));
    }

}
