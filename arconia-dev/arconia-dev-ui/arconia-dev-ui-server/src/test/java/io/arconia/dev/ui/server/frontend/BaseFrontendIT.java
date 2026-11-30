package io.arconia.dev.ui.server.frontend;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.junit.UsePlaywright;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

import io.arconia.core.bootstrap.BootstrapMode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The base of the frontend tests. A real browser opens the Dev UI of a running application the way
 * a developer does, so that behavior that only happens in the browser, such as routing and
 * filtering, is covered too.
 * <p>
 * The test classes share one application, with the pages of {@link FrontendTestApplication},
 * served under a context path. It starts with the first test that needs it and stops with the
 * JVM, so a test that changes what the application shows puts it back afterwards. A class whose
 * tests stop the application starts one of its own instead. Each test gets its own page, and
 * fails when the browser reports an error, which no page of the Dev UI should cause.
 */
@UsePlaywright(DevUiBrowser.class)
abstract class BaseFrontendIT {

    private static ConfigurableApplicationContext shared;

    private static ConfigurableApplicationContext own;

    private final List<String> errors = new CopyOnWriteArrayList<>();

    private final List<String> expectedFailedRequests = new CopyOnWriteArrayList<>();

    /**
     * Starts an application for the tests of the current class only, in place of the shared one,
     * for tests that stop it.
     */
    static void startOwnApplication() {
        own = run(0);
    }

    static void stopOwnApplication() {
        if (own != null) {
            own.close();
            own = null;
        }
    }

    /**
     * Stops the application of the current class and starts it again on the same port, as a
     * restart during development does. The given code runs while the application is away.
     */
    static void restartApplication(Runnable whileAway) {
        int port = port();
        own.close();
        own = null;
        whileAway.run();
        own = run(port);
    }

    private static ConfigurableApplicationContext application() {
        if (own != null) {
            return own;
        }
        if (shared == null) {
            shared = run(0);
        }
        return shared;
    }

    private static int port() {
        return ((WebServerApplicationContext) application()).getWebServer().getPort();
    }

    /**
     * The Dev UI only starts in dev mode. The mode is set while the application starts and
     * cleared right after, so that it doesn't reach the other tests that run in the same JVM.
     */
    private static ConfigurableApplicationContext run(int port) {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, "dev");
        try {
            return new SpringApplicationBuilder(FrontendTestApplication.class)
                    .properties("server.port=" + port, "server.servlet.context-path=/app")
                    .run();
        } finally {
            System.clearProperty(BootstrapMode.SYSTEM_PROPERTY);
        }
    }

    @BeforeEach
    void recordErrors(Page page) {
        page.onConsoleMessage(message -> {
            if ("error".equals(message.type()) && !isExpectedFailedRequest(message.text(), message.location())) {
                this.errors.add(message.text() + " (" + message.location() + ")");
            }
        });
        page.onPageError(this.errors::add);
    }

    @AfterEach
    void noErrorsInTheBrowser() {
        assertThat(this.errors).isEmpty();
    }

    /**
     * Expects a request of the Dev UI to fail, which the browser reports as an error,
     * such as the request for a page the application doesn't have.
     */
    void expectFailedRequest(String path) {
        this.expectedFailedRequests.add(devUi(path));
    }

    private boolean isExpectedFailedRequest(String text, String location) {
        return text.startsWith("Failed to load resource")
                && this.expectedFailedRequests.stream().anyMatch(location::startsWith);
    }

    /**
     * Returns a bean of the application, so that a test can change what a page shows.
     */
    static <T> T bean(Class<T> type) {
        return application().getBean(type);
    }

    /**
     * Returns the address of a Dev UI path, as the browser opens it.
     */
    static String devUi(String path) {
        return "http://localhost:" + port() + "/app/a/dev" + path;
    }

    /**
     * Returns the address of a Dev UI page, as the browser opens it.
     */
    static String pageUrl(String pageId) {
        return devUi("/pages/" + pageId);
    }

}
