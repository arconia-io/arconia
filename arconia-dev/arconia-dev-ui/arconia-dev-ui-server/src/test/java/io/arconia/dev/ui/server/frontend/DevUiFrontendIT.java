package io.arconia.dev.ui.server.frontend;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.SpringBootVersion;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Frontend tests of {@code app.js}, the root element of the Dev UI, and {@code arconia-page.js},
 * the element that loads a page and shows it: the navigation between the pages, what the Dev UI
 * shows for an address without a page, and the color scheme.
 */
class DevUiFrontendIT extends BaseFrontendIT {

    private static final String BASE_TITLE = "Application · Arconia Dev UI";

    @Nested
    class Navigation {

        @Test
        void devUiOpensOnTheOverviewOfTheApplication(Page page) {
            page.navigate(devUi("/"));

            assertThat(page).hasURL(pageUrl("overview"));
            // The summary names the application, so the title of the page is only there for
            // screen readers.
            assertThat(heading(page, "Overview")).hasClass("visually-hidden");
            // The summary has its own name, separate from the card of the application.
            assertThat(page.getByRole(AriaRole.REGION, new Page.GetByRoleOptions().setName("Summary").setExact(true))).isVisible();
            assertThat(page.getByRole(AriaRole.REGION, new Page.GetByRoleOptions().setName("Application").setExact(true))).hasCount(1);
        }

        /**
         * Each kind of page, built in or contributed, loads its content in the browser. A script
         * that fails to load, such as one importing a library missing from the import map, is
         * reported by the browser and fails the test.
         */
        @ParameterizedTest
        @CsvSource({ "properties, Properties", "services, Services", "settings, Settings" })
        void pageIsShownWithItsTitle(String pageId, String title, Page page) {
            page.navigate(pageUrl(pageId));

            assertThat(heading(page, title)).isVisible();
            assertThat(page).hasTitle(title + " · " + BASE_TITLE);
        }

        /**
         * Going to another page shows it without reloading the Dev UI, which would close the
         * console and its log. A value that a script left on the window would be gone after a
         * reload.
         */
        @Test
        void linkOfTheNavigationShowsThePageWithoutLoadingTheDevUiAgain(Page page) {
            page.navigate(pageUrl("overview"));
            assertThat(heading(page, "Overview")).isVisible();
            page.evaluate("window.loadedOnce = true");

            navigationLink(page, "Settings").click();

            assertThat(page).hasURL(pageUrl("settings"));
            assertThat(heading(page, "Settings")).isVisible();
            assertThat(page).hasTitle("Settings · " + BASE_TITLE);
            assertThat(page.evaluate("window.loadedOnce")).isEqualTo(true);
        }

        /**
         * The overview starts with what the application is and when it started, which is how to see
         * that it has restarted. It doesn't mention dev mode, the only mode the Dev UI exists in.
         */
        @Test
        void overviewStartsWithWhatTheApplicationIsAndWhenItStarted(Page page) {
            page.navigate(pageUrl("overview"));

            Locator summary = page.getByRole(AriaRole.REGION, new Page.GetByRoleOptions().setName("Summary"));
            assertThat(summary.locator(".identity > p")).hasText(java.util.regex.Pattern.compile("^Started at (\\w{3} \\d{1,2}, )?\\d{2}:\\d{2}$"));
            assertThat(summary).not().containsText("dev mode");
        }

        /**
         * Help is one click away on every page: the documentation and the forms of the
         * repository, each in a new tab.
         */
        @Test
        void helpButtonShowsWhereToFindHelp(Page page) {
            page.navigate(pageUrl("services"));

            page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Help").setExact(true)).click();

            Locator links = page.locator(".arconia-help").getByRole(AriaRole.LINK);
            assertThat(links).containsText(new String[] { "Documentation", "Report a bug", "Request a feature" });
            for (int index = 0; index < 3; index++) {
                assertThat(links.nth(index)).hasAttribute("target", "_blank");
            }
        }

        /**
         * What the application runs on is shown below the navigation, on every page.
         */
        @Test
        void versionOfSpringBootIsBelowTheNavigation(Page page) {
            page.navigate(pageUrl("services"));

            Locator platform = page.locator(".platform");
            assertThat(platform).hasText("Spring Boot " + SpringBootVersion.getVersion());
            org.assertj.core.api.Assertions.assertThat(platform.boundingBox().y)
                    .isGreaterThan(page.getByRole(AriaRole.NAVIGATION).boundingBox().y + page.getByRole(AriaRole.NAVIGATION).boundingBox().height - 1);
        }

        @Test
        void currentPageIsMarkedInTheNavigation(Page page) {
            page.navigate(pageUrl("overview"));

            navigationLink(page, "Settings").click();

            assertThat(navigationLink(page, "Settings")).hasAttribute("aria-current", "page");
            assertThat(navigationLink(page, "Overview")).not().hasAttribute("aria-current", "page");
        }

        @Test
        void backAndForwardSwitchPagesWithoutLoadingTheDevUiAgain(Page page) {
            page.navigate(pageUrl("overview"));
            assertThat(heading(page, "Overview")).isVisible();
            page.evaluate("window.loadedOnce = true");
            navigationLink(page, "Settings").click();
            assertThat(heading(page, "Settings")).isVisible();

            page.goBack();

            assertThat(page).hasURL(pageUrl("overview"));
            assertThat(heading(page, "Overview")).isVisible();

            page.goForward();

            assertThat(page).hasURL(pageUrl("settings"));
            assertThat(heading(page, "Settings")).isVisible();
            assertThat(page.evaluate("window.loadedOnce")).isEqualTo(true);
        }

        private static Locator navigationLink(Page page, String title) {
            return page.getByRole(AriaRole.NAVIGATION).getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(title).setExact(true));
        }

    }

    @Nested
    class UnknownPage {

        @Test
        void pageTheApplicationDoesNotHaveIsNotFound(Page page) {
            expectFailedRequest("/api/pages/missing");

            page.navigate(pageUrl("missing"));

            assertThat(heading(page, "Page not found")).isVisible();
            assertThat(page.getByText("There's no page at this address.")).isVisible();
        }

        /**
         * An address that cannot belong to a page isn't requested from the application, and is
         * shown the same way as a page the application doesn't have.
         */
        @Test
        void addressThatCannotBeTheOneOfAPageIsNotFound(Page page) {
            page.navigate(pageUrl("Not_A_Page"));

            assertThat(heading(page, "Page not found")).isVisible();
            assertThat(page.getByText("There's no page at this address.")).isVisible();
        }

        @Test
        void titleOfThePreviousPageIsNotKept(Page page) {
            page.navigate(pageUrl("settings"));
            assertThat(page).hasTitle("Settings · " + BASE_TITLE);

            page.evaluate("navigation.navigate('" + pageUrl("Not_A_Page") + "')");

            assertThat(heading(page, "Page not found")).isVisible();
            assertThat(page).hasTitle(BASE_TITLE);
        }

        /**
         * The content of a page can arrive after the developer has moved on to another page.
         * It is then ignored, and the title stays the one of the page that is shown.
         */
        @Test
        void titleOfAPageThatWasLeftBeforeItLoadedIsNotShown(Page page) {
            List<Route> held = new CopyOnWriteArrayList<>();
            page.navigate(pageUrl("queue"));
            page.route("**/api/pages/settings", held::add);
            page.evaluate("navigation.navigate('" + pageUrl("settings") + "')");
            page.waitForCondition(() -> !held.isEmpty());

            page.evaluate("navigation.navigate('" + pageUrl("queue") + "')");
            assertThat(heading(page, "Queue")).isVisible();
            page.waitForResponse("**/api/pages/settings", () -> held.getFirst().resume());
            // Give the page that was left the time to handle its content, as it would.
            page.evaluate("() => new Promise(done => requestAnimationFrame(() => requestAnimationFrame(done)))");

            assertThat(page).hasTitle("Queue · " + BASE_TITLE);
        }

    }

    @Nested
    class ColorScheme {

        /**
         * The button cycles from following the operating system to the light scheme, then the dark
         * one, and back. The choice is remembered, and applied before the page is shown when it is
         * reloaded.
         */
        @Test
        void chosenColorSchemeIsAppliedAndRemembered(Page page) {
            page.navigate(pageUrl("overview"));
            assertThat(colorScheme(page)).isEqualTo("");

            colorSchemeButton(page, "Color scheme: system. Click to use the light one.").click();

            assertThat(colorSchemeButton(page, "Color scheme: light. Click to use the dark one.")).isVisible();
            assertThat(colorScheme(page)).isEqualTo("light");

            colorSchemeButton(page, "Color scheme: light. Click to use the dark one.").click();
            page.reload();

            assertThat(colorSchemeButton(page, "Color scheme: dark. Click to follow the system.")).isVisible();
            assertThat(colorScheme(page)).isEqualTo("dark");

            colorSchemeButton(page, "Color scheme: dark. Click to follow the system.").click();
            page.reload();

            assertThat(colorSchemeButton(page, "Color scheme: system. Click to use the light one.")).isVisible();
            assertThat(colorScheme(page)).isEqualTo("");
        }

        private static Locator colorSchemeButton(Page page, String label) {
            return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(label).setExact(true));
        }

        private static Object colorScheme(Page page) {
            return page.evaluate("document.documentElement.style.colorScheme");
        }

    }

    private static Locator heading(Page page, String title) {
        return page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(title).setLevel(1));
    }

}
