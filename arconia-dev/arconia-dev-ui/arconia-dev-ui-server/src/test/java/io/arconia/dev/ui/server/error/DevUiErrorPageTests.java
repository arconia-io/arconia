package io.arconia.dev.ui.server.error;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.arconia.dev.ui.server.error.ApplicationEndpoints.Endpoint;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiErrorPage}.
 */
class DevUiErrorPageTests {

    @Test
    void welcomePageExplainsHowToAddFirstEndpointWhenThereIsNone() {
        String page = DevUiErrorPage.welcome(List.of(), "/shop").html();

        assertThat(page)
                .contains("<h1>Your application is up and running</h1>")
                .contains("Add your first endpoint")
                .contains("@GetMapping(&quot;/&quot;)")
                .contains("<a class=\"dev-ui\" href=\"/shop/a/dev/\">Open the Dev UI</a>")
                .contains("<link rel=\"stylesheet\" href=\"/shop/a/dev/static/app/error-pages.css\">");
    }

    @Test
    void welcomePageInvitesToOpenTheDevUiAndOtherPagesDoNot() {
        assertThat(DevUiErrorPage.welcome(List.of(), "/shop").html())
                .contains("<div class=\"welcome\">")
                .contains("configuration, logs, and the services it uses.</p>")
                .contains("<a class=\"open\" href=\"/shop/a/dev/\">Open the Dev UI</a>");
        assertThat(DevUiErrorPage.notFound("/boks", List.of(), "").html())
                .doesNotContain("class=\"welcome\"")
                .doesNotContain("class=\"open\"");
    }

    @Test
    void welcomePageListsTheEndpointsOfTheApplicationWhenThereAreSome() {
        String page = DevUiErrorPage.welcome(List.of(new Endpoint("GET", "/books"), new Endpoint("POST", "/books")), "/shop").html();

        assertThat(page)
                .contains("Your endpoints")
                .contains("<span class=\"methods\">GET</span><a href=\"/shop/books\">/books</a>")
                .contains("<span class=\"methods\">POST</span><code>/books</code>")
                .doesNotContain("Add your first endpoint");
    }

    @Test
    void notFoundPageNamesThePathAndListsTheEndpoints() {
        String page = DevUiErrorPage.notFound("/boks", List.of(new Endpoint("", "/books/{id}")), "").html();

        assertThat(page)
                .contains("<h1>Nothing here</h1>")
                .contains("Your application has nothing at <code>/boks</code>.")
                .contains("<span class=\"methods\">ANY</span><code>/books/{id}</code>")
                .contains("<a class=\"dev-ui\" href=\"/a/dev/\">Open the Dev UI</a>");
    }

    @Test
    void errorPageHasButtonToCopyTheStackTraceWhichIsHiddenUntilItsScriptRuns() {
        String page = DevUiErrorPage.error(HttpStatus.INTERNAL_SERVER_ERROR, "GET", "/books",
                new IllegalStateException("The catalog is closed"), List.of(), "/shop").html();

        assertThat(page)
                .containsPattern("<button [^>]*class=\"copy\"[^>]*aria-label=\"Copy the stack trace\"[^>]* hidden>")
                .contains("<script type=\"module\" src=\"/shop/a/dev/static/app/error-pages.js\"></script>");
    }

    @Test
    void errorPageWithoutAnExceptionHasNoScript() {
        String page = DevUiErrorPage.error(HttpStatus.NOT_ACCEPTABLE, "GET", "/books", null, List.of(), "").html();

        assertThat(page).doesNotContain("<script").doesNotContain("class=\"copy\"");
    }

    @Test
    void errorPageShowsTheExceptionAndItsStackTrace() {
        String page = DevUiErrorPage.error(HttpStatus.INTERNAL_SERVER_ERROR, "GET", "/books",
                new IllegalStateException("The catalog is closed"), List.of(), "").html();

        assertThat(page)
                .contains("<h1>500 Internal Server Error</h1>")
                .contains("Your application failed to handle <code>GET /books</code>.")
                .contains("<h2>java.lang.IllegalStateException</h2>", "<p class=\"message\">The catalog is closed</p>")
                .contains("<details class=\"trace\" open>")
                .contains(">java.lang.IllegalStateException: The catalog is closed")
                .contains("at io.arconia.dev.ui.server.error.DevUiErrorPageTests.errorPageShowsTheExceptionAndItsStackTrace")
                .doesNotContain("<input");
    }

    @Test
    void messageTooLongToShowIsCutShort() {
        String message = "x".repeat(DevUiErrorPage.MAX_MESSAGE_LENGTH + 5);

        String page = DevUiErrorPage.error(HttpStatus.INTERNAL_SERVER_ERROR, "GET", "/books",
                new IllegalStateException(message), List.of(), "").html();

        assertThat(page).contains("<p class=\"message\">" + "x".repeat(DevUiErrorPage.MAX_MESSAGE_LENGTH) + "... (5 more characters)</p>");
    }

    @Test
    void errorPageStartsFromTheRootCauseAndOffersTheOriginalOrder() {
        Exception exception = new IllegalStateException("The catalog is closed", new IllegalArgumentException("No such shelf"));

        String page = DevUiErrorPage.error(HttpStatus.INTERNAL_SERVER_ERROR, "GET", "/books", exception, List.of(), "").html();

        assertThat(page)
                .contains("<h2>java.lang.IllegalArgumentException</h2>")
                .contains("<p class=\"message\">No such shelf</p>")
                .containsPattern("<input [^>]*id=\"trace-root-cause\"[^>]* checked>")
                .contains(">Root cause first</label>", ">Original order</label>")
                .contains("aria-label=\"Stack trace, root cause first\">java.lang.IllegalArgumentException: No such shelf")
                .contains("aria-label=\"Stack trace, original order\">java.lang.IllegalStateException: The catalog is closed");
    }

    @Test
    void errorPageTellsTheFramesOfTheApplicationApart() {
        String page = DevUiErrorPage.error(HttpStatus.INTERNAL_SERVER_ERROR, "GET", "/books",
                new IllegalStateException("The catalog is closed"), List.of("io.arconia.dev.ui.server"), "").html();

        assertThat(page)
                .contains("<span class=\"application\">\tat io.arconia.dev.ui.server.error.DevUiErrorPageTests.errorPageTellsTheFramesOfTheApplicationApart")
                .contains("<span class=\"library\">\tat ");
    }

    @Test
    void stackTraceIsClosedForRequestThatTheApplicationRejected() {
        String page = DevUiErrorPage.error(HttpStatus.BAD_REQUEST, "POST", "/books",
                new IllegalArgumentException("The title is missing"), List.of(), "").html();

        assertThat(page)
                .contains("<h1>400 Bad Request</h1>")
                .contains("Your application rejected <code>POST /books</code>.")
                .contains("<p class=\"message\">The title is missing</p>")
                .contains("<details class=\"trace\">");
    }

    @Test
    void pageForTheErrorPathOpenedDirectlySaysThatNothingFailed() {
        String page = DevUiErrorPage.nothingFailed("/error", "").html();

        assertThat(page)
                .contains("<h1>Nothing went wrong</h1>")
                .contains("<code>/error</code> is where Spring Boot sends a request that failed.")
                .doesNotContain("<pre");
    }

    @Test
    void errorPageHasNoExceptionWhenThereIsNone() {
        String page = DevUiErrorPage.error(HttpStatus.FORBIDDEN, "GET", "/admin", null, List.of(), "").html();

        assertThat(page).contains("<h1>403 Forbidden</h1>").doesNotContain("<pre");
    }

    @Test
    void textFromTheRequestAndTheApplicationIsEscaped() {
        String script = "<script>alert(1)</script>";

        assertThat(DevUiErrorPage.notFound("/" + script, List.of(new Endpoint("GET", "/" + script)), "").html())
                .doesNotContain(script);
        assertThat(DevUiErrorPage.error(HttpStatus.BAD_REQUEST, "<b>", "/" + script, new IllegalArgumentException(script), List.of(), "").html())
                .doesNotContain(script);
    }

    @Test
    void pageIsWrittenAsHtml() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        DevUiErrorPage.welcome(List.of(), "").render(Map.of(), new MockHttpServletRequest(), response);

        assertThat(response.getContentType()).isEqualTo("text/html;charset=UTF-8");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(response.getHeader("Content-Security-Policy")).isEqualTo("frame-ancestors 'none'");
        assertThat(response.getContentAsString()).startsWith("<!DOCTYPE html>");
    }

}
