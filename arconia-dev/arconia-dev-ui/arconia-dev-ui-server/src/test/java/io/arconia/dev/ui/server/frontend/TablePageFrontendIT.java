package io.arconia.dev.ui.server.frontend;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import io.arconia.dev.ui.server.frontend.FrontendTestApplication.Features;
import io.arconia.dev.ui.server.frontend.FrontendTestApplication.Settings;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Frontend tests of {@code arconia-table-page.js}, the element that shows the table of a page,
 * here the settings and the features of {@link FrontendTestApplication}.
 */
class TablePageFrontendIT extends BaseFrontendIT {

    @Nested
    class Filter {

        /**
         * The filter is kept in the address of the page, which the browser reports as a navigation.
         * Showing the page again for it would take the focus away after each key press.
         */
        @Test
        void filterKeepsTheFocusWhileTyping(Page page) {
            page.navigate(pageUrl("settings"));

            filter(page).pressSequentially("orders.");

            assertThat(filter(page)).isFocused();
            assertThat(filter(page)).hasValue("orders.");
            assertThat(page).hasURL(pageUrl("settings") + "?filter=orders.");
            assertThat(count(page)).hasText("3 of 5 rows");
        }

        @Test
        void filterInTheAddressIsAppliedWhenThePageOpens(Page page) {
            page.navigate(pageUrl("settings") + "?filter=catalog.");

            assertThat(filter(page)).hasValue("catalog.");
            assertThat(count(page)).hasText("2 of 5 rows");

            page.reload();

            assertThat(filter(page)).hasValue("catalog.");
            assertThat(count(page)).hasText("2 of 5 rows");
        }

        @Test
        void clearedFilterIsRemovedFromTheAddress(Page page) {
            page.navigate(pageUrl("settings") + "?filter=catalog.");

            filter(page).fill("");

            assertThat(page).hasURL(pageUrl("settings"));
            assertThat(count(page)).hasText("5 rows");
        }

        /**
         * The address follows the filter a moment after the last key press. A table that was
         * left in that moment must not put its filter in the address of what replaced it.
         */
        @Test
        void filterOfATableThatWasLeftIsNotPutInTheAddress(Page page) {
            page.navigate(pageUrl("settings"));

            filter(page).fill("orders.");
            page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Settings").setExact(true)).click();

            assertThat(filter(page)).hasValue("");
            // Longer than the address waits for the filter.
            page.waitForTimeout(600);
            assertThat(page).hasURL(pageUrl("settings"));
        }

    }

    @Nested
    class Secrets {

        @Test
        void secretIsShownOnlyWhenAskedFor(Page page) {
            page.navigate(pageUrl("settings") + "?filter=catalog.password");
            assertThat(cell(page, "••••••••")).isVisible();
            assertThat(page.getByRole(AriaRole.GRIDCELL, new Page.GetByRoleOptions().setName("Hidden value"))).isVisible();

            button(page, "Show the value").click();

            assertThat(cell(page, "hunter2")).isVisible();

            button(page, "Hide the value").click();

            assertThat(cell(page, "••••••••")).isVisible();
            assertThat(cell(page, "hunter2")).hasCount(0);
        }

        /**
         * Typing part of a secret doesn't reveal, through the remaining rows, whether it matches,
         * even once the secret is shown.
         */
        @Test
        void secretIsNeverMatchedByTheFilter(Page page) {
            page.navigate(pageUrl("settings") + "?filter=catalog.password");
            button(page, "Show the value").click();

            filter(page).fill("hunter2");

            assertThat(count(page)).hasText("0 of 5 rows");
            assertThat(page.getByText("No rows match the filter.")).isVisible();
        }

    }

    @Nested
    class Groups {

        @AfterEach
        void restoreSettings() {
            bean(Settings.class).reset();
        }

        @Test
        void chosenKindShowsItsRowsOnly(Page page) {
            page.navigate(pageUrl("settings"));

            chooseKind(page, "Credential");

            assertThat(count(page)).hasText("2 of 5 rows");
            assertThat(cell(page, "catalog.password")).isVisible();
            assertThat(cell(page, "orders.token")).isVisible();
        }

        /**
         * The content of a page is reloaded after something on it changed the application, and may
         * no longer have the kind that was chosen.
         */
        @Test
        void kindThatIsGoneIsNoLongerChosen(Page page) {
            page.navigate(pageUrl("settings"));
            chooseKind(page, "Credential");
            assertThat(count(page)).hasText("2 of 5 rows");

            bean(Settings.class).remove("Credential");
            page.evaluate("document.querySelector('arconia-table-page').dispatchEvent(new CustomEvent('arconia-change', { bubbles: true }))");

            assertThat(count(page)).hasText("3 rows");
            assertThat(kind(page)).hasText("Kind: any");
        }

        private static void chooseKind(Page page, String kind) {
            kind(page).click();
            page.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName(kind)).click();
        }

        /**
         * Finds the select of the kinds, which shows the chosen one.
         */
        private static Locator kind(Page page) {
            return page.getByRole(AriaRole.COMBOBOX, new Page.GetByRoleOptions().setName("Kind"));
        }

    }

    @Nested
    class Details {

        @Test
        void clickOnARowOpensAndClosesItsDetails(Page page) {
            page.navigate(pageUrl("settings") + "?filter=orders.retries");

            cell(page, "orders.retries").click();

            assertThat(detailsButton(page)).hasAttribute("aria-expanded", "true");
            assertThat(page.getByText("application.properties")).isVisible();
            // The description of the row comes first, without a label, and the details have no
            // icons.
            Locator details = page.locator("arconia-table-page .details");
            assertThat(details.locator(".description")).hasText("A setting of the shop.");
            assertThat(details.locator("dt")).hasText("Source");
            assertThat(details.locator("vaadin-icon")).hasCount(0);
            org.assertj.core.api.Assertions.assertThat(details.locator(".description").boundingBox().y)
                    .isLessThan(details.locator("dl").boundingBox().y);

            cell(page, "orders.retries").click();

            assertThat(detailsButton(page)).hasAttribute("aria-expanded", "false");
        }

        /**
         * The table itself would use the Enter key to move into a cell, but here it opens and
         * closes a row, as the Space key does.
         */
        @Test
        void enterOnARowOpensAndClosesItsDetails(Page page) {
            page.navigate(pageUrl("settings") + "?filter=orders.retries");
            cell(page, "orders.retries").click();
            assertThat(detailsButton(page)).hasAttribute("aria-expanded", "true");

            page.keyboard().press("Enter");

            assertThat(detailsButton(page)).hasAttribute("aria-expanded", "false");

            page.keyboard().press("Enter");

            assertThat(detailsButton(page)).hasAttribute("aria-expanded", "true");
        }

        /**
         * A row without details has nothing to open, so the Enter key does what it does in any
         * table: it moves into the cell, to the button or the choice it holds.
         */
        @Test
        void enterOnARowWithoutDetailsMovesIntoTheCell(Page page) {
            page.navigate(pageUrl("modules/catalog/products") + "?filter=chair");
            cell(page, "chair").click();
            page.keyboard().press("ArrowRight");
            page.keyboard().press("ArrowRight");

            page.keyboard().press("Enter");

            assertThat(button(page, "Sell out chair")).isFocused();
        }

        @Test
        void enterOnTheButtonOfASecretShowsItWithoutOpeningTheRow(Page page) {
            page.navigate(pageUrl("settings") + "?filter=catalog.password");

            button(page, "Show the value").focus();
            page.keyboard().press("Enter");

            assertThat(cell(page, "hunter2")).isVisible();
            assertThat(detailsButton(page)).hasAttribute("aria-expanded", "false");
        }

        @Test
        void detailsButtonOpensAndClosesTheDetailsOfItsRow(Page page) {
            page.navigate(pageUrl("settings") + "?filter=orders.retries");
            assertThat(page.getByRole(AriaRole.COLUMNHEADER, new Page.GetByRoleOptions().setName("Details"))).hasCount(1);

            detailsButton(page).click();

            assertThat(detailsButton(page)).hasAttribute("aria-expanded", "true");
            assertThat(page.getByText("application.properties")).isVisible();

            detailsButton(page).click();

            assertThat(detailsButton(page)).hasAttribute("aria-expanded", "false");
            assertThat(page.getByText("application.properties")).isHidden();
        }

    }

    @Nested
    class Statuses {

        /**
         * A status is shown in the color of its level, which is also given in words for those who
         * don't see the color. A neutral status has neither.
         */
        @Test
        void statusIsShownAndSaidByWhatItMeans(Page page) {
            page.navigate(pageUrl("features"));

            Locator enabled = status(page, "Enabled");
            Locator disabled = status(page, "Disabled");
            assertThat(enabled).hasAttribute("theme", "success");
            assertThat(enabled).hasText("Enabled, OK");
            assertThat(disabled).not().hasAttribute("theme", "success");
            assertThat(disabled).hasText("Disabled");
        }

        @Test
        void rowsAreFilteredByTheTextOfTheirStatus(Page page) {
            page.navigate(pageUrl("features") + "?filter=disabled");

            assertThat(count(page)).hasText("1 of 2 rows");
            assertThat(status(page, "Disabled")).isVisible();
            assertThat(status(page, "Enabled")).hasCount(0);
        }

        private static Locator status(Page page, String text) {
            return page.locator("vaadin-grid vaadin-badge:visible", new Page.LocatorOptions().setHasText(text));
        }

    }

    @Nested
    class Sorting {

        /**
         * Numbers are sorted by value. As text, 10 would come before 2.
         */
        @Test
        void columnOfNumbersIsSortedByTheirValue(Page page) {
            page.navigate(pageUrl("queue"));
            await().untilAsserted(() -> Assertions.assertThat(positions(page)).containsExactly("10", "2", "1", "12", "9", "11", "3"));

            sorter(page, "Position").click();

            await().untilAsserted(() -> Assertions.assertThat(positions(page)).containsExactly("1", "2", "3", "9", "10", "11", "12"));

            sorter(page, "Position").click();

            await().untilAsserted(() -> Assertions.assertThat(positions(page)).containsExactly("12", "11", "10", "9", "3", "2", "1"));
        }

        /**
         * A text column is sorted as text, ignoring case.
         */
        @Test
        void columnOfTextsIsSortedAsTexts(Page page) {
            page.navigate(pageUrl("queue"));

            sorter(page, "Order").click();

            await().untilAsserted(() -> Assertions.assertThat(positions(page)).containsExactly("1", "10", "11", "12", "2", "3", "9"));
        }

        private static Locator sorter(Page page, String column) {
            return page.locator("vaadin-grid vaadin-grid-sorter", new Page.LocatorOptions().setHasText(column));
        }

        /**
         * Returns the positions in the order the rows are on screen right now, from the top. The
         * table takes a moment to sort its rows, so the assertion is retried until it holds.
         */
        @SuppressWarnings("unchecked")
        private static java.util.List<String> positions(Page page) {
            return (java.util.List<String>) page.evaluate("""
                    () => [...document.querySelectorAll('vaadin-grid vaadin-grid-cell-content')]
                        .filter((cell) => cell.offsetParent && /^\\d+$/.test(cell.textContent.trim()))
                        .sort((first, second) => first.getBoundingClientRect().top - second.getBoundingClientRect().top)
                        .map((cell) => cell.textContent.trim())
                    """);
        }

    }

    @Nested
    class BadgesAndLinks {

        @Test
        void badgeStandsOutAsMuchAsItsEmphasisSays(Page page) {
            page.navigate(pageUrl("endpoints"));

            // Each emphasis has its own background, and a badge without one has another.
            Assertions.assertThat(java.util.List.of(background(badge(page, "GET")), background(badge(page, "DELETE")), background(badge(page, "Any"))))
                    .doesNotHaveDuplicates();
        }

        @Test
        void rowsAreFilteredByTheTextOfTheirBadgesAndLinks(Page page) {
            page.navigate(pageUrl("endpoints") + "?filter=delete");
            assertThat(count(page)).hasText("1 of 3 rows");

            page.navigate(pageUrl("endpoints") + "?filter=/orders");
            assertThat(count(page)).hasText("2 of 3 rows");
        }

        /**
         * A link opens in a new tab, and a click on it doesn't open the row.
         */
        @Test
        void linkOpensInANewTabWithoutOpeningTheRow(Page page) {
            page.navigate(pageUrl("endpoints"));
            Locator link = page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("/orders (opens in a new tab)"));
            assertThat(link).hasAttribute("href", "/app/orders");

            Page opened = page.waitForPopup(link::click);

            opened.close();
            assertThat(page.getByText("application/json")).hasCount(0);

            link.focus();
            page.keyboard().press("Enter");
            assertThat(page.getByText("application/json")).hasCount(0);
        }

        /**
         * A table whose rows form a whole lets the developer copy a column of the rows shown, one
         * per line. The clipboard of the browser is replaced here to see what it receives.
         */
        @Test
        void columnOfTheRowsShownIsCopied(Page page) {
            page.navigate(pageUrl("endpoints") + "?filter=/orders");
            page.evaluate("navigator.clipboard.writeText = async (text) => { window.copiedText = text; }");

            button(page, "Copy").click();

            assertThat(button(page, "Copied")).isVisible();
            Assertions.assertThat(page.evaluate("window.copiedText")).isEqualTo("OrdersController#orders\nOrdersController#cancel");
        }

        @Test
        void columnThatTheBrowserRefusesToCopyIsToldAbout(Page page) {
            page.navigate(pageUrl("endpoints") + "?filter=/orders");
            page.evaluate("() => { navigator.clipboard.writeText = async () => { throw new DOMException('Not allowed', 'NotAllowedError'); }; }");

            button(page, "Copy").click();

            assertThat(page.getByText("Couldn't copy. Your browser didn't allow access to the clipboard.")).isVisible();
            assertThat(button(page, "Copied")).hasCount(0);
        }

        @Test
        void tableWithoutAColumnToCopyHasNoButtonForIt(Page page) {
            page.navigate(pageUrl("settings"));

            assertThat(count(page)).isVisible();
            assertThat(button(page, "Copy")).hasCount(0);
        }

        @Test
        void codeIsShownInTheFontOfCode(Page page) {
            page.navigate(pageUrl("endpoints"));

            assertThat(cell(page, "OrdersController#orders")).isVisible();
            Assertions.assertThat(font(cell(page, "OrdersController#orders"))).endsWith("monospace");
            Assertions.assertThat(font(cell(page, "OrdersController#cancel"))).doesNotContain("monospace");
        }

        /**
         * Returns the font the text of the given element is shown in.
         */
        private static String font(Locator locator) {
            return (String) locator.evaluate("""
                    element => {
                        const text = document.createTreeWalker(element, NodeFilter.SHOW_TEXT, (node) => node.textContent.trim()
                            ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_SKIP).nextNode();
                        return getComputedStyle(text.parentElement).fontFamily;
                    }""");
        }

        private static String background(Locator badge) {
            return (String) badge.evaluate("badge => getComputedStyle(badge).backgroundColor");
        }

        private static Locator badge(Page page, String text) {
            return page.locator("vaadin-grid vaadin-badge:visible", new Page.LocatorOptions().setHasText(text));
        }

    }

    @Nested
    class Choices {

        @AfterEach
        void restoreFeatures() {
            bean(Features.class).reset();
        }

        /**
         * The page is reloaded after a choice, so that it shows what the choice changed beyond the
         * cell itself, and it stays as the developer arranged it.
         */
        @Test
        void chosenOptionIsAppliedAndThePageShowsWhatItChanged(Page page) {
            page.navigate(pageUrl("features") + "?filter=search");
            assertThat(choice(page, "Switch of search")).hasText("Off");
            assertThat(cell(page, "Disabled")).isVisible();

            choose(page, "Switch of search", "On");

            assertThat(cell(page, "Enabled")).isVisible();
            assertThat(choice(page, "Switch of search")).hasText("On");
            assertThat(filter(page)).hasValue("search");
            assertThat(count(page)).hasText("1 of 2 rows");
            Assertions.assertThat(bean(Features.class).isOn("search")).isTrue();
        }

        @Test
        void rejectedOptionIsToldAndTheCellGoesBackToWhatItShowed(Page page) {
            expectFailedRequest("/api/pages/features/actions/switch");
            page.navigate(pageUrl("features") + "?filter=payments");

            choose(page, "Switch of payments", "Off");

            assertThat(page.getByText("Payments cannot be turned off from here")).isVisible();
            assertThat(choice(page, "Switch of payments")).hasText("On");
            assertThat(cell(page, "Enabled")).isVisible();
        }

        /**
         * An action can accept an option and leave things as they were, or settle on another
         * option. The cell shows what the application has, not what the developer chose.
         */
        @Test
        void cellShowsWhatTheApplicationKeptWhenItIsNotTheChosenOption(Page page) {
            bean(Features.class).freeze();
            page.navigate(pageUrl("features") + "?filter=search");

            page.waitForResponse("**/api/pages/features", () -> choose(page, "Switch of search", "On"));

            assertThat(cell(page, "Disabled")).isVisible();
            assertThat(choice(page, "Switch of search")).hasText("Off");
        }

        /**
         * A click or the Enter key on a row opens its details, except when it targets the choice of
         * the row.
         */
        @Test
        void choiceKeepsTheClickAndTheEnterKeyForItself(Page page) {
            page.navigate(pageUrl("features") + "?filter=search");

            choice(page, "Switch of search").click();

            assertThat(option(page, "On")).isVisible();
            assertThat(detailsButton(page)).hasAttribute("aria-expanded", "false");

            page.keyboard().press("Escape");
            assertThat(option(page, "On")).isHidden();
            choice(page, "Switch of search").focus();
            page.keyboard().press("Enter");

            assertThat(option(page, "On")).isVisible();
            assertThat(detailsButton(page)).hasAttribute("aria-expanded", "false");
        }

        private static void choose(Page page, String name, String option) {
            choice(page, name).click();
            option(page, option).click();
        }

        private static Locator choice(Page page, String name) {
            return page.getByRole(AriaRole.COMBOBOX, new Page.GetByRoleOptions().setName(name));
        }

        private static Locator option(Page page, String name) {
            return page.getByRole(AriaRole.OPTION, new Page.GetByRoleOptions().setName(name).setExact(true));
        }

    }

    private static Locator detailsButton(Page page) {
        return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Details").setExact(true));
    }

    private static Locator filter(Page page) {
        return page.getByRole(AriaRole.TEXTBOX, new Page.GetByRoleOptions().setName("Filter the rows of the table"));
    }

    private static Locator count(Page page) {
        return page.locator("arconia-table-page .count");
    }

    /**
     * Returns the content of a cell on screen. The table reuses the elements of its cells, and
     * keeps some of them out of view, so only the visible ones count.
     */
    private static Locator cell(Page page, String text) {
        return page.locator("vaadin-grid vaadin-grid-cell-content:visible", new Page.LocatorOptions().setHasText(text));
    }

    private static Locator button(Page page, String name) {
        return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name));
    }

}
