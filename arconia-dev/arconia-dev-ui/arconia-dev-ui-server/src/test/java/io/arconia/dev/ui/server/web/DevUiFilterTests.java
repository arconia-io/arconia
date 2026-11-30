package io.arconia.dev.ui.server.web;

import java.io.IOException;
import java.util.List;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServlet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.json.BasicJsonTester;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link DevUiFilter}.
 */
@ExtendWith(OutputCaptureExtension.class)
class DevUiFilterTests {

    private final BasicJsonTester json = new BasicJsonTester(getClass());

    private final RecordingServlet servlet = new RecordingServlet();

    private final DevUiFilter filter = new DevUiFilter(this.servlet, new DevUiAccess());

    @Test
    void rejectedRequestGetsForbiddenStatusWithoutErrorDispatch() throws Exception {
        MockHttpServletRequest request = request("evil.example.com");
        MockHttpServletResponse response = new MockHttpServletResponse();

        this.filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).isEqualTo("The Dev UI only accepts requests for the local machine");
        assertThat(response.getErrorMessage()).isNull();
    }

    @Test
    void everyAnswerForbidsTheBrowserToGuessItsType() throws Exception {
        MockHttpServletResponse accepted = new MockHttpServletResponse();
        MockHttpServletResponse rejected = new MockHttpServletResponse();

        this.filter.doFilter(request("localhost"), accepted, new MockFilterChain());
        this.filter.doFilter(request("evil.example.com"), rejected, new MockFilterChain());

        assertThat(accepted.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(rejected.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
    }

    @Test
    void acceptedRequestGoesStraightToTheServletAndNotThroughTheOtherFilters() throws Exception {
        MockHttpServletRequest request = request("localhost");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain filterChain = new MockFilterChain();

        this.filter.doFilter(request, response, filterChain);

        assertThat(this.servlet.request).isSameAs(request);
        assertThat(this.servlet.response).isSameAs(response);
        assertThat(filterChain.getRequest()).isNull();
    }

    @Test
    void rejectedRequestGoesNeitherToTheServletNorThroughTheOtherFilters() throws Exception {
        MockFilterChain filterChain = new MockFilterChain();

        this.filter.doFilter(request("evil.example.com"), new MockHttpServletResponse(), filterChain);

        assertThat(this.servlet.request).isNull();
        assertThat(filterChain.getRequest()).isNull();
    }

    @ParameterizedTest
    @MethodSource("failures")
    void failureOfTheServletIsAnsweredHereAndNotLeftToTheApplication(Throwable failure, CapturedOutput output) throws Exception {
        this.servlet.failure = failure;
        MockHttpServletResponse response = new MockHttpServletResponse();

        this.filter.doFilter(request("localhost"), response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString())
                .isEqualTo("The Dev UI failed to handle the request. See the application log for the reason.");
        assertThat(response.getErrorMessage()).isNull();
        assertThat(output).contains("The Dev UI failed to handle the request '/a/dev'").contains(failure.getMessage());
    }

    static List<Throwable> failures() {
        return List.of(new IllegalStateException("Broken page"), new NoClassDefFoundError("com/example/Missing"),
                new ServletException("Broken servlet"));
    }

    @Test
    void responseThatCannotBeWrittenIsNotReportedAsFailure(CapturedOutput output) throws Exception {
        this.servlet.failure = new IOException("Broken pipe");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setCommitted(true);

        this.filter.doFilter(request("localhost"), response, new MockFilterChain());

        assertThat(output).doesNotContain("Broken pipe").doesNotContain("failed to handle");
    }

    @Test
    void responseThatCannotBeWrittenBeforeItStartsGetsServerErrorStatus() throws Exception {
        this.servlet.failure = new IOException("Broken pipe");
        MockHttpServletResponse response = new MockHttpServletResponse();

        this.filter.doFilter(request("localhost"), response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString()).isEmpty();
    }

    @Test
    void failureAfterTheResponseHasStartedLeavesTheResponseAsItIs() throws Exception {
        this.servlet.failure = new IllegalStateException("Broken page");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setStatus(200);
        response.setCommitted(true);

        this.filter.doFilter(request("localhost"), response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void rejectedHostIsReportedOnce(CapturedOutput output) throws Exception {
        for (int i = 0; i < 3; i++) {
            this.filter.doFilter(request("evil.example.com"), new MockHttpServletResponse(), new MockFilterChain());
        }
        this.filter.doFilter(request("other.example.com"), new MockHttpServletResponse(), new MockFilterChain());

        assertThat(output.getOut().split("the host 'evil.example.com' is not the local machine", -1)).hasSize(2);
        assertThat(output).contains("the host 'other.example.com' is not the local machine");
    }

    /**
     * A page reported as the error of another request, or resumed after asynchronous handling,
     * must still come from the local machine.
     */
    @ParameterizedTest
    @EnumSource(value = DispatcherType.class, names = { "ERROR", "ASYNC" })
    void requestDispatchedAgainIsCheckedAgain(DispatcherType dispatcherType) throws Exception {
        MockHttpServletRequest request = request("evil.example.com");
        request.setDispatcherType(dispatcherType);
        MockHttpServletResponse response = new MockHttpServletResponse();

        this.filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(this.servlet.request).isNull();
    }

    @Test
    void reportedRejectionsAreCappedSoThatTheLogCannotBeFilled(CapturedOutput output) throws Exception {
        for (int i = 0; i < 60; i++) {
            this.filter.doFilter(request("evil" + i + ".example.com"), new MockHttpServletResponse(), new MockFilterChain());
        }

        assertThat(output.getOut().split("Rejected a Dev UI request", -1)).hasSize(51);
    }

    @Test
    void headRequestGoesToTheServletWithoutTheHeaderOfTheDevUi() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("HEAD", "/a/dev/");

        this.filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(this.servlet.request).isSameAs(request);
    }

    @Test
    void mutatingRequestGoesToTheServletWithTheHeaderOfTheDevUi() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/a/dev/api/actions/restart");
        request.addHeader("Arconia-Dev-UI", "1");

        this.filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(this.servlet.request).isSameAs(request);
    }

    @Test
    void mutatingRequestIsForbiddenWithoutTheHeaderOfTheDevUi(CapturedOutput output) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/a/dev/api/actions/restart");
        request.setServerPort(8080);
        request.addHeader("Origin", "http://localhost:8080");
        MockHttpServletResponse response = new MockHttpServletResponse();

        this.filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).isEqualTo("The Dev UI only accepts a mutating request from the Dev UI itself");
        assertThat(this.servlet.request).isNull();
        assertThat(output).contains("a POST request changes something, and is only accepted from the Dev UI itself, with the 'Arconia-Dev-UI' header.");
    }

    @Test
    void requestSentByAPageOfAnotherOriginIsForbidden(CapturedOutput output) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/a/dev/api/actions/restart");
        request.addHeader("Arconia-Dev-UI", "1");
        request.addHeader("Origin", "https://evil.example.com");
        MockHttpServletResponse response = new MockHttpServletResponse();

        this.filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).isEqualTo("The Dev UI only accepts requests sent by its own pages");
        assertThat(this.servlet.request).isNull();
        assertThat(output).contains("the request was sent by a page of 'https://evil.example.com', another origin.");
    }

    @Test
    void requestToTheApiIsForbiddenWithTheJsonOfAnError() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/a/dev/api/pages/loggers/actions/level");
        request.setPathInfo("/api/pages/loggers/actions/level");
        MockHttpServletResponse response = new MockHttpServletResponse();

        this.filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).isEqualTo("application/json");
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "error": {
                    "status": 403,
                    "message": "The Dev UI only accepts a mutating request from the Dev UI itself"
                  }
                }
                """);
        assertThat(this.servlet.request).isNull();
    }

    @Test
    void servletCannotBeNull() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new DevUiFilter(null, new DevUiAccess()))
                .withMessage("servlet cannot be null");
    }

    @Test
    void accessCannotBeNull() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new DevUiFilter(this.servlet, null))
                .withMessage("access cannot be null");
    }

    private static final class RecordingServlet extends HttpServlet {

        private ServletRequest request;

        private ServletResponse response;

        private Throwable failure;

        @Override
        public void service(ServletRequest request, ServletResponse response) throws ServletException, IOException {
            switch (this.failure) {
                case null -> {}
                case IOException ex -> throw ex;
                case ServletException ex -> throw ex;
                case RuntimeException ex -> throw ex;
                case Error ex -> throw ex;
                default -> throw new IllegalStateException(this.failure);
            }
            this.request = request;
            this.response = response;
        }

    }

    private static MockHttpServletRequest request(String host) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/a/dev");
        request.setServerName(host);
        return request;
    }

}
