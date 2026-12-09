package io.arconia.dev.ui.server.frontend;

import java.time.Duration;
import java.util.regex.Pattern;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import io.arconia.dev.ui.server.frontend.FrontendTestApplication.ServerLog;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Frontend tests of {@code arconia-cards-page.js}, the element that shows the cards of a page,
 * here the card of the catalog service of {@link FrontendTestApplication}.
 */
class CardsPageFrontendIT extends BaseFrontendIT {

    @Nested
    class PropertiesLink {

        @Test
        void propertiesLinkShowsThePropertiesUnderThePrefixOfTheCard(Page page) {
            page.navigate(pageUrl("services"));

            page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Properties of Catalog")).click();

            assertThat(page).hasURL(pageUrl("properties") + "?filter=server.");
            assertThat(heading(page, "Properties")).isVisible();
            assertThat(filter(page)).hasValue("server.");
        }

        @Test
        void backAndForwardKeepTheFilterOfTheProperties(Page page) {
            page.navigate(pageUrl("services"));
            page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Properties of Catalog")).click();
            assertThat(filter(page)).hasValue("server.");

            page.goBack();

            assertThat(heading(page, "Services")).isVisible();

            page.goForward();

            assertThat(heading(page, "Properties")).isVisible();
            assertThat(filter(page)).hasValue("server.");
        }

        /**
         * A link to the page already shown, with another prefix, shows the page again with the new
         * filter, as the card of a Dev Service does on the Properties page.
         */
        @Test
        void linkToThePageAlreadyShownAppliesItsFilter(Page page) {
            page.navigate(pageUrl("properties") + "?filter=server.");
            assertThat(filter(page)).hasValue("server.");

            page.evaluate("""
                    url => {
                        const link = Object.assign(document.createElement('a'), { href: url, textContent: 'Spring properties' });
                        document.querySelector('main').append(link);
                    }""", pageUrl("properties") + "?filter=spring.");
            page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Spring properties")).click();

            assertThat(page).hasURL(pageUrl("properties") + "?filter=spring.");
            assertThat(filter(page)).hasValue("spring.");
        }

    }

    @Nested
    class Information {

        /**
         * A value moves to its own line before it is broken, and is broken when it is wider than
         * the card, as a class name can be. It never overflows its card.
         */
        @Test
        void valueWiderThanItsCardIsBrokenAndStaysInside(Page page) {
            page.navigate(pageUrl("services"));
            Locator card = page.locator("vaadin-card");
            Locator value = card.getByText("ConcurrentMapCacheManagerOfTheCatalog");
            double oneLine = value.boundingBox().height;

            card.evaluate("card => { card.style.width = '16rem'; }");

            await().untilAsserted(() -> {
                assertThat(value.boundingBox().height).isGreaterThan(oneLine);
                assertThat(value.boundingBox().x + value.boundingBox().width).isLessThanOrEqualTo(card.boundingBox().x + card.boundingBox().width);
            });
        }

    }

    @Nested
    class Mappings {

        /**
         * A mapping shows the source and the target, with a word between them for assistive
         * technologies where an arrow is drawn. A mapping to the same value shows it once.
         */
        @Test
        void mappingsAreShownAsChipsNextToTheirLabel(Page page) {
            page.navigate(pageUrl("services"));

            Locator ports = page.getByTitle("The ports of the catalog, each with the port of this machine.");
            assertThat(ports).containsText("Ports");
            assertThat(page.locator("vaadin-card dd.mappings").first().locator("span.mapping")).hasText(new String[] { "5432 to 54321", "8080" });
        }

        /**
         * An item with more mappings than it shows at first has a button after its chips, which
         * shows the others and then fewer again.
         */
        @Test
        void manyMappingsShowTheOthersOnRequest(Page page) {
            page.navigate(pageUrl("services"));

            Locator listeners = page.locator("vaadin-card dd.mappings").nth(1);
            assertThat(listeners.locator("span.mapping")).hasCount(3);
            Locator more = listeners.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("+5 more"));
            assertThat(more).hasAttribute("aria-expanded", "false");

            more.click();

            assertThat(listeners.locator("span.mapping")).hasCount(8);
            Locator fewer = listeners.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Show fewer"));
            assertThat(fewer).hasAttribute("aria-expanded", "true");

            fewer.click();

            assertThat(listeners.locator("span.mapping")).hasCount(3);
        }

    }

    @Nested
    class Status {

        /**
         * The color of a status shows whether it is a problem, and assistive technologies get the
         * same information in words.
         */
        @Test
        void levelOfAStatusIsSaidAsWellAsShown(Page page) {
            page.navigate(pageUrl("services"));

            Locator status = badge(page, "Running");
            assertThat(status).hasAttribute("theme", "success");
            assertThat(status).hasText("Running, OK");
            assertThat(status.locator(".visually-hidden")).hasText(", OK");
        }

        /**
         * A tag shows what makes a card different, without the color of a status. Its meaning is
         * shown when the developer points at it, and is available to assistive technologies.
         */
        @Test
        void tagIsShownBeforeTheStatusWithWhatItMeans(Page page) {
            page.navigate(pageUrl("services"));

            Locator tag = badge(page, "Shared");
            Locator status = badge(page, "Running");
            // The tag comes before the status, next to it rather than above it.
            assertThat(tag.boundingBox().x + tag.boundingBox().width).isLessThanOrEqualTo(status.boundingBox().x);
            assertThat(tag).hasText("Shared: Other applications use the catalog too.");
            assertThat(tag).hasAttribute("title", "Other applications use the catalog too.");
            assertThat(tag).not().hasAttribute("theme", "success");
        }

    }

    @Nested
    class Open {

        /**
         * Everything a card can open is in one list: a link is a link that opens in a new tab, and
         * a log is a button, since it opens in a dialog on the page.
         */
        @Test
        void linksAndLogsOfACardAreRowsOfOneList(Page page) {
            page.navigate(pageUrl("services"));

            Locator list = page.locator("vaadin-card").getByRole(AriaRole.LIST,
                    new Locator.GetByRoleOptions().setName("Pages and links of Catalog"));
            assertThat(list.getByRole(AriaRole.LISTITEM)).hasText(new String[] { "Console (opens in a new tab)",
                    "Dashboards (opens in a new tab)", "Access log", "Server log", "Audit log" });
            Locator console = list.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Console"));
            assertThat(console).hasAttribute("href", "https://catalog.example.com");
            assertThat(console).hasAttribute("target", "_blank");
            assertThat(list.getByRole(AriaRole.BUTTON)).hasCount(3);
            // A row starts with the icon of what it opens, which a link can choose.
            Locator dashboards = list.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Dashboards"));
            assertThat(dashboards.locator("vaadin-icon").first()).hasAttribute("src", Pattern.compile("/chart-spline\\.svg"));
            // A row is as wide as the list, whether it is a link or a button.
            assertThat(list.getByRole(AriaRole.BUTTON).first().boundingBox().width).isEqualTo(console.boundingBox().width);
        }

    }

    @Nested
    class LogDialog {

        @Test
        void logOfACardOpensInADialogNamedAfterIt(Page page) {
            page.navigate(pageUrl("services"));

            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Server log").setExact(true)).click();

            assertThat(logDialog(page, "Catalog: Server log")).hasAttribute("opened", "");
            assertThat(logDialog(page, "Catalog: Server log").getByText("Server started")).isVisible();
        }

        /**
         * A log is followed for as long as somebody watches it, so it must stop being followed once
         * its dialog is closed. The server only notices when it next writes to the browser, so the
         * log keeps writing until it does. The same goes for the browsers of earlier tests that
         * opened this log, which are gone before this test starts.
         */
        @Test
        void closedDialogNoLongerFollowsTheLog(Page page) {
            ServerLog serverLog = bean(ServerLog.class);
            stopFollowersThatAreGone(serverLog);
            page.navigate(pageUrl("services"));
            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Server log").setExact(true)).click();
            Locator dialog = logDialog(page, "Catalog: Server log");
            assertThat(dialog.getByText("Request handled")).isVisible();
            assertThat(serverLog.viewers()).isEqualTo(1);

            dialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Close")).click();

            // A closed dialog has no title.
            assertThat(page.locator("vaadin-dialog:not(.arconia-confirmation)")).not().hasAttribute("opened", "");
            stopFollowersThatAreGone(serverLog);
        }

        /**
         * Writes to the log until every viewer whose browser has gone has noticed it and stopped.
         */
        private static void stopFollowersThatAreGone(ServerLog serverLog) {
            await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
                serverLog.write("Request handled");
                assertThat(serverLog.viewers()).isZero();
            });
        }

        /**
         * Finds the dialog of a log by its title. Its content is shown in an overlay, so the dialog
         * itself never counts as visible.
         */
        private static Locator logDialog(Page page, String title) {
            return page.locator("vaadin-dialog[aria-label='" + title + "']");
        }

    }

    private static Locator badge(Page page, String text) {
        return page.locator("vaadin-card vaadin-badge", new Page.LocatorOptions().setHasText(text));
    }

    private static Locator heading(Page page, String title) {
        return page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(title).setLevel(1));
    }

    private static Locator filter(Page page) {
        return page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Filter the rows of the table"));
    }

}
