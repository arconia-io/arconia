package io.arconia.dev.ui.server.frontend;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.assertions.LocatorAssertions;
import com.microsoft.playwright.options.AriaRole;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringBootVersion;

import io.arconia.dev.ui.server.frontend.FrontendTestApplication.Catalog;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

/**
 * Frontend tests of the modules: the page with their cards, the pages of a module shown under it,
 * and the actions of a module, here with the modules of {@link FrontendTestApplication}.
 */
class ModulesFrontendIT extends BaseFrontendIT {

    private static final String BASE_TITLE = "Application · Arconia Dev UI";

    @AfterEach
    void restock() {
        bean(Catalog.class).restock();
    }

    @Nested
    class Cards {

        @Test
        void cardOfAModuleShowsWhatTheModuleTells(Page page) {
            page.navigate(pageUrl("modules"));

            assertThat(heading(page, "Modules")).isVisible();
            Locator card = card(page, "Catalog");
            assertThat(card.getByText("The products of the shop.")).isVisible();
            assertThat(card.locator("[slot='header-suffix'] vaadin-badge")).containsText("Open");
            assertThat(card.getByText("In stock")).isVisible();
            assertThat(card.getByText("30", new Locator.GetByTextOptions().setExact(true))).isVisible();
            assertThat(card.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Storefront"))).isVisible();
            assertThat(card.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Documentation of Catalog (opens in a new tab)")))
                    .hasAttribute("href", "https://docs.example.com/catalog");
            assertThat(card.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Properties of Catalog")))
                    .hasAttribute("href", "/app/a/dev/pages/properties?filter=server.");
        }

        /**
         * The versions are not on the card. They are shown on request, and closed with the Escape
         * key.
         */
        @Test
        void versionsOfTheLibrariesOfAModuleAreShownWhenAskedFor(Page page) {
            page.navigate(pageUrl("modules"));
            Locator versions = page.locator("vaadin-popover[aria-label='Versions of Catalog']");
            assertThat(card(page, "Catalog").getByText(SpringBootVersion.getVersion())).isHidden();

            button(page, "Versions of Catalog").click();

            // The dialog itself takes no room on the page. Its content is what is visible.
            assertThat(versions.getByRole(AriaRole.TERM).first()).isVisible();
            assertThat(versions.getByRole(AriaRole.TERM)).hasText(new String[] { "Spring Boot", "Shop" });
            assertThat(versions.getByRole(AriaRole.DEFINITION)).hasText(new String[] { SpringBootVersion.getVersion(), "—" });

            page.keyboard().press("Escape");

            assertThat(versions.getByRole(AriaRole.TERM)).hasCount(0);
        }

        @Test
        void cardListsThePagesOfItsModuleWithTheirNumbers(Page page) {
            page.navigate(pageUrl("modules"));

            Locator pages = card(page, "Catalog").getByRole(AriaRole.LIST,
                    new Locator.GetByRoleOptions().setName("Pages and links of Catalog"));
            // The pages of the module come first, then its links, in the same list.
            assertThat(pages.getByRole(AriaRole.LINK)).hasCount(3);
            assertThat(pages.getByRole(AriaRole.LINK).last()).containsText("Storefront");
            assertThat(pages.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Products"))).containsText("3");
            assertThat(pages.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Suppliers")))
                    .hasAttribute("href", "/app/a/dev/pages/modules/catalog/suppliers");
        }

        @Test
        void moduleThatFailsSaysSoOnItsCardNextToTheOthers(Page page) {
            page.navigate(pageUrl("modules"));

            assertThat(card(page, "Payments").getByRole(AriaRole.ALERT))
                    .hasText("Couldn't load the module 'Payments': The payment provider is unreachable");
            assertThat(card(page, "Catalog").getByText("The products of the shop.")).isVisible();
        }

    }

    @Nested
    class Pages {

        /**
         * Going from the card of a module to one of its pages, from one page to another, and back
         * to the modules shows each without reloading the Dev UI. A value that a script left on the
         * window would be gone after a reload.
         */
        @Test
        void pagesOfAModuleAreShownUnderItWithoutLoadingTheDevUiAgain(Page page) {
            page.navigate(pageUrl("modules"));
            assertThat(heading(page, "Modules")).isVisible();
            page.evaluate("window.loadedOnce = true");

            card(page, "Catalog").getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName("Products")).click();

            assertThat(page).hasURL(pageUrl("modules/catalog/products"));
            assertThat(heading(page, "Catalog")).isVisible();
            assertThat(page).hasTitle("Products · Catalog · " + BASE_TITLE);
            assertThat(tab(page, "Products")).hasAttribute("aria-current", "page");
            assertThat(tab(page, "Suppliers")).not().hasAttribute("aria-current", "page");
            // The versions of the libraries are behind a button, as on the card of the module,
            // after the links about the module.
            Locator header = page.locator("arconia-page > .module");
            // The visible text, without the versions, which are present but hidden.
            assertThat(header).hasText("Catalog", new LocatorAssertions.HasTextOptions().setUseInnerText(true));
            assertThat(button(page, "Versions of Catalog")).isVisible();
            assertThat(cell(page, "gift-card")).isVisible();
            assertThat(page.locator("vaadin-side-nav-item[current]")).hasAttribute("path", "/app/a/dev/pages/modules");

            tab(page, "Suppliers").click();

            assertThat(page).hasURL(pageUrl("modules/catalog/suppliers"));
            assertThat(tab(page, "Suppliers")).hasAttribute("aria-current", "page");
            assertThat(cell(page, "Acme")).isVisible();

            page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Modules").setExact(true)).last().click();

            assertThat(page).hasURL(pageUrl("modules"));
            assertThat(heading(page, "Modules")).isVisible();
            Assertions.assertThat(page.evaluate("window.loadedOnce")).isEqualTo(true);
        }

        /**
         * A module has no page of its own, so its address without one of its pages is not found.
         */
        @ParameterizedTest
        @ValueSource(strings = { "modules/catalog", "modules/payments", "modules/unknown" })
        void addressOfAModuleWithoutAPageIsNotFound(String address, Page page) {
            page.navigate(pageUrl(address));

            assertThat(heading(page, "Page not found")).isVisible();
        }

        @Test
        void pageThatAModuleDoesNotHaveIsNotFound(Page page) {
            expectFailedRequest("/api/modules/catalog/pages/unknown");

            page.navigate(pageUrl("modules/catalog/unknown"));

            assertThat(heading(page, "Page not found")).isVisible();
            assertThat(page).hasTitle(BASE_TITLE);
        }

    }

    @Nested
    class Actions {

        /**
         * An action that cannot be undone only runs once the developer confirms it. Cancelling, or
         * closing the dialog, leaves everything as it is.
         */
        @Test
        void actionThatAsksForAConfirmationIsPerformedOnceAgreedTo(Page page) {
            page.navigate(pageUrl("modules"));
            assertThat(card(page, "Catalog").getByText("30", new Locator.GetByTextOptions().setExact(true))).isVisible();

            // The button of an action that cannot be undone shows it with its color.
            assertThat(button(page, "Empty")).hasAttribute("theme", "error");
            assertThat(button(page, "Restock")).not().hasAttribute("theme", "error");
            button(page, "Empty").click();

            Locator dialog = page.locator("vaadin-dialog.arconia-confirmation");
            assertThat(dialog).hasAttribute("opened", "");
            assertThat(dialog).hasAttribute("aria-label", "Empty: Catalog");
            assertThat(dialog).containsText("This removes the stock of every product. It cannot be undone.");
            Assertions.assertThat(bean(Catalog.class).inStock()).isEqualTo(30);

            dialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Cancel")).click();

            assertThat(dialog).not().hasAttribute("opened", "");
            Assertions.assertThat(bean(Catalog.class).inStock()).isEqualTo(30);

            button(page, "Empty").click();
            page.keyboard().press("Escape");

            assertThat(dialog).not().hasAttribute("opened", "");
            Assertions.assertThat(bean(Catalog.class).inStock()).isEqualTo(30);

            button(page, "Empty").click();
            dialog.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Empty")).click();

            assertThat(page.getByText("The catalog was emptied")).isVisible();
            assertThat(card(page, "Catalog").getByText("0", new Locator.GetByTextOptions().setExact(true))).isVisible();
            Assertions.assertThat(bean(Catalog.class).inStock()).isEqualTo(0);
        }

        /**
         * The cards are reloaded after an action, so that they show what it changed.
         */
        @Test
        void actionOfAModuleIsPerformedAndTold(Page page) {
            bean(Catalog.class).sellOut("chair");
            page.navigate(pageUrl("modules"));
            assertThat(card(page, "Catalog").getByText("20", new Locator.GetByTextOptions().setExact(true))).isVisible();

            button(page, "Restock").click();

            assertThat(page.getByText("The catalog was restocked")).isVisible();
            assertThat(card(page, "Catalog").getByText("30", new Locator.GetByTextOptions().setExact(true))).isVisible();
            Assertions.assertThat(bean(Catalog.class).inStock()).isEqualTo(30);
        }

        @Test
        void actionOfAModuleThatFailsIsTold(Page page) {
            expectFailedRequest("/api/modules/catalog/actions/audit");
            page.navigate(pageUrl("modules"));

            button(page, "Audit").click();

            assertThat(page.getByText("The action 'audit' of the module 'Catalog' failed: The audit trail is offline")).isVisible();
            assertThat(button(page, "Audit")).isEnabled();
        }

        /**
         * The page is reloaded after a row button is clicked, and the details of the row stay
         * closed, because the click is for the button.
         */
        @Test
        void buttonOfARowDoesWhatItSaysForThatRow(Page page) {
            page.navigate(pageUrl("modules/catalog/products") + "?filter=chair");
            assertThat(cell(page, "10")).isVisible();

            button(page, "Sell out chair").click();

            assertThat(cell(page, "0")).isVisible();
            assertThat(page.locator("arconia-table-page .count")).hasText("1 of 3 rows");
            Assertions.assertThat(bean(Catalog.class).inStock()).isEqualTo(20);
        }

        /**
         * A second click while the action is running doesn't trigger it again, and the button keeps
         * the focus.
         */
        @Test
        void buttonOfARowClickedTwiceAsksForItsActionOnce(Page page) {
            List<String> asked = new CopyOnWriteArrayList<>();
            page.onRequest(request -> {
                if (request.method().equals("POST") && request.url().endsWith("/actions/sell-out")) {
                    asked.add(request.url());
                }
            });
            page.navigate(pageUrl("modules/catalog/products") + "?filter=chair");
            assertThat(cell(page, "10")).isVisible();

            button(page, "Sell out chair").dblclick();

            assertThat(cell(page, "0")).isVisible();
            assertThat(button(page, "Sell out chair")).isFocused();
            Assertions.assertThat(asked).hasSize(1);
        }

        @Test
        void buttonOfARowThatIsRefusedIsTold(Page page) {
            expectFailedRequest("/api/modules/catalog/pages/products/actions/sell-out");
            page.navigate(pageUrl("modules/catalog/products") + "?filter=gift");

            button(page, "Sell out gift-card").click();

            assertThat(page.getByText("Gift cards cannot sell out")).isVisible();
            assertThat(cell(page, "10")).isVisible();
        }

    }

    private static Locator card(Page page, String title) {
        return page.locator("arconia-cards-page vaadin-card", new Page.LocatorOptions().setHas(page.getByText(title, new Page.GetByTextOptions().setExact(true))));
    }

    private static Locator tab(Page page, String title) {
        return page.getByRole(AriaRole.NAVIGATION, new Page.GetByRoleOptions().setName("Pages of Catalog"))
                .getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(title));
    }

    private static Locator heading(Page page, String title) {
        return page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(title).setLevel(1));
    }

    private static Locator button(Page page, String name) {
        return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(name).setExact(true));
    }

    /**
     * Returns the content of a cell on screen. The table reuses the elements of its cells, and
     * keeps some of them out of view, so only the visible ones count.
     */
    private static Locator cell(Page page, String text) {
        return page.locator("vaadin-grid vaadin-grid-cell-content:visible", new Page.LocatorOptions().setHasText(text));
    }

}
