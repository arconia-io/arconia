package io.arconia.dev.ui.server.frontend;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Route;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.BoundingBox;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Frontend tests of what the Dev UI does while the application restarts, as it does during
 * development. It waits for the application to come back, then reloads itself, since the
 * application may have changed.
 * <p>
 * The behavior is spread over {@code api.js}, {@code app.js}, {@code arconia-page.js} and {@code
 * arconia-console.js}, so the tests are named after the scenario.
 */
class ApplicationRestartFrontendIT extends BaseFrontendIT {

    private static final Logger logger = LoggerFactory.getLogger("com.example.shop.OrderService");

    /**
     * The tests stop the application, so they get one of their own.
     */
    @BeforeAll
    static void startApplication() {
        startOwnApplication();
    }

    @AfterAll
    static void stopApplication() {
        stopOwnApplication();
    }

    /**
     * While the application is away, the requests of the Dev UI to its API cannot reach it, and the
     * browser reports them as errors. The Dev UI requests nothing else meanwhile: everything it
     * shows while it waits, including the icon of its message, was already loaded.
     */
    @BeforeEach
    void expectRequestsWhileTheApplicationIsAway() {
        expectFailedRequest("/api/");
    }

    /**
     * The console follows the logs of the application the whole time, so it is the first to notice
     * that the application is away, and it continues with the logs when the application is back.
     */
    @Test
    void openConsoleWaitsForTheApplicationAndGoesOnWhenItIsBack(Page page) {
        page.navigate(pageUrl("overview"));
        consoleButton(page).click();
        logger.info("Last order before the restart");
        assertThat(line(page, "Last order before the restart")).isVisible();

        restartApplication(() -> assertThat(page.locator("arconia-console .count")).containsText("Waiting for the application..."));

        // The console marks where the previous run of the application ends.
        assertThat(page.locator("arconia-console [role=log] .line:has-text('Last order before the restart') ~ .marker",
                new Page.LocatorOptions().setHasText("The application was restarted"))).isVisible();
        assertThat(page.locator("arconia-console .count")).not().containsText("Waiting for the application");
    }

    /**
     * A page that is opened while the application is away waits for it. Once the application is
     * back, its response shows that it was restarted, and the Dev UI reloads.
     */
    @Test
    void pageWaitsForTheApplicationAndTheDevUiLoadsAgainWhenItIsBack(Page page) {
        page.navigate(pageUrl("overview"));
        assertThat(heading(page, "Overview")).isVisible();
        page.evaluate("window.loadedOnce = true");

        restartApplication(() -> {
            page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Settings").setExact(true)).click();
            assertThat(heading(page, "Waiting for the application")).isVisible();
        });

        assertThat(heading(page, "Settings")).isVisible();
        assertThat(page.evaluate("window.loadedOnce")).isNull();
    }

    /**
     * Any response from a restarted application shows that it is a new run, and the Dev UI reloads
     * to show it.
     */
    @Test
    void devUiLoadsAgainOnTheFirstAnswerOfARestartedApplication(Page page) {
        page.navigate(pageUrl("overview"));
        assertThat(heading(page, "Overview")).isVisible();
        page.evaluate("window.loadedOnce = true");

        restartApplication(() -> {});
        page.getByRole(AriaRole.LINK, new Page.GetByRoleOptions().setName("Settings").setExact(true)).click();

        assertThat(heading(page, "Settings")).isVisible();
        assertThat(page.evaluate("window.loadedOnce")).isNull();
    }

    /**
     * A developer who restarts the application from the IDE and comes back to the Dev UI finds it
     * reloaded, without doing anything.
     */
    @Test
    void devUiLoadsAgainWhenTheDeveloperComesBackToItAfterARestart(Page page) {
        page.navigate(pageUrl("settings"));
        assertThat(heading(page, "Settings")).isVisible();
        page.evaluate("window.loadedOnce = true");

        restartApplication(() -> {
            // The application doesn't respond yet, and the content on screen is left as it is.
            page.evaluate("window.dispatchEvent(new Event('focus'))");
            assertThat(heading(page, "Settings")).isVisible();
        });
        page.evaluate("window.dispatchEvent(new Event('focus'))");

        page.waitForFunction("!window.loadedOnce");
        assertThat(heading(page, "Settings")).isVisible();
    }

    /**
     * When the application is away as the Dev UI opens, there is no navigation to show yet. The
     * message replaces the page, and the logs stay at the bottom of the window.
     */
    @Test
    void devUiThatOpensWhileTheApplicationIsAwayWaitsForItAboveTheLogs(Page page) {
        page.route("**/api/pages", Route::abort);
        page.navigate(pageUrl("overview"));

        assertThat(heading(page, "Waiting for the application")).isVisible();
        BoundingBox console = page.locator("arconia-console").boundingBox();
        // The content area leaves a few pixels below the console, as on any page.
        Assertions.assertThat(console.y + console.height).isCloseTo(page.viewportSize().height, Assertions.within(10.0));

        page.unroute("**/api/pages");

        assertThat(heading(page, "Overview")).isVisible();
    }

    /**
     * A Dev UI that could not be initialized responds that it is not available. That is not an
     * application to wait for, so the developer sees the message, which says where to look for the
     * reason.
     */
    @Test
    void devUiThatIsNotAvailableSaysSoInsteadOfWaiting(Page page) {
        page.route("**/api/pages", route -> route.fulfill(new Route.FulfillOptions().setStatus(503).setContentType("application/json")
                .setBody("""
                        { "error": { "status": 503, "message": "The Dev UI is not available. See the application log for the reason." } }
                        """)));
        page.navigate(pageUrl("overview"));

        assertThat(page.getByText("The Dev UI is not available. See the application log for the reason.")).isVisible();
        assertThat(heading(page, "Waiting for the application")).not().isVisible();
    }

    private static Locator consoleButton(Page page) {
        return page.locator("arconia-console").getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Logs").setExact(true));
    }

    private static Locator line(Page page, String text) {
        return page.locator("arconia-console").getByRole(AriaRole.LOG).locator(".line", new Locator.LocatorOptions().setHasText(text));
    }

    private static Locator heading(Page page, String title) {
        return page.getByRole(AriaRole.HEADING, new Page.GetByRoleOptions().setName(title).setLevel(1));
    }

}
