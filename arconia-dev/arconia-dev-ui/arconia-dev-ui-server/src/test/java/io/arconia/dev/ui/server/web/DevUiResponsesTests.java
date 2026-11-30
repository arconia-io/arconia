package io.arconia.dev.ui.server.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.json.BasicJsonTester;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiResponses}.
 */
class DevUiResponsesTests {

    private final BasicJsonTester json = new BasicJsonTester(getClass());

    @Test
    void statusIsWrittenAsTheCompleteResponse() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        DevUiResponses.writeStatus(response, 404, "Not Found");

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(response.getContentType()).isEqualTo("text/plain;charset=UTF-8");
        assertThat(response.getContentAsString()).isEqualTo("Not Found");
        assertThat(response.getErrorMessage()).isNull();
    }

    @Test
    void statusOfARequestToTheApiIsWrittenAsTheJsonOfAnError() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", DevUiServlet.BASE_PATH);
        request.setPathInfo("/api/pages");
        MockHttpServletResponse response = new MockHttpServletResponse();

        DevUiResponses.writeStatus(request, response, 405, "Method Not Allowed");

        assertThat(response.getStatus()).isEqualTo(405);
        assertThat(response.getContentType()).isEqualTo("application/json");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "error": {
                    "status": 405,
                    "message": "Method Not Allowed"
                  }
                }
                """);
        assertThat(response.getErrorMessage()).isNull();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "/", "/pages/loggers", "/static/app/app.js", "/api" })
    void statusOfAnyOtherRequestIsWrittenAsPlainText(String pathInfo) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", DevUiServlet.BASE_PATH);
        request.setPathInfo(pathInfo);
        MockHttpServletResponse response = new MockHttpServletResponse();

        DevUiResponses.writeStatus(request, response, 405, "Method Not Allowed");

        assertThat(response.getContentType()).isEqualTo("text/plain;charset=UTF-8");
        assertThat(response.getContentAsString()).isEqualTo("Method Not Allowed");
    }

}
