package io.arconia.dev.ui.server.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.annotation.JsonInclude;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes the responses of the Dev UI.
 */
final class DevUiResponses {

    static final JsonMapper jsonMapper = JsonMapper.builder()
            .changeDefaultPropertyInclusion(inclusion -> inclusion.withValueInclusion(JsonInclude.Include.NON_NULL))
            .build();

    private static final String CONTENT_TYPE = new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8).toString();

    private DevUiResponses() {}

    /**
     * Writes a status with a message as the complete response, in the format the request
     * expects: a JSON error for an API request, so that the frontend can show the message,
     * and plain text for any other request.
     */
    static void writeStatus(HttpServletRequest request, HttpServletResponse response, int status, String message) throws IOException {
        String path = request.getPathInfo();
        if (path != null && path.startsWith(DevUiApi.PATH)) {
            writeError(response, status, message);
        } else {
            writeStatus(response, status, message);
        }
    }

    /**
     * Writes a status with a plain text message as the complete response. Unlike
     * {@code sendError}, this doesn't trigger the error handling of the application, which
     * would replace the response with the application's own error page or error body.
     */
    static void writeStatus(HttpServletResponse response, int status, String message) throws IOException {
        byte[] body = message.getBytes(StandardCharsets.UTF_8);
        response.setStatus(status);
        response.setContentType(CONTENT_TYPE);
        response.setContentLength(body.length);
        response.getOutputStream().write(body);
    }

    /**
     * Writes an API error, with a message for the developer.
     */
    static void writeError(HttpServletResponse response, int status, String message) throws IOException {
        writeJson(response, status, new ErrorResponseJson(new ErrorJson(status, message)));
    }

    static void writeJson(HttpServletResponse response, int status, Object body) throws IOException {
        byte[] json = jsonMapper.writeValueAsBytes(body);
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue());
        response.setContentLength(json.length);
        response.getOutputStream().write(json);
    }

    /**
     * The reason to show the developer for a failure: its message, or its type when it has none.
     */
    static String reason(Throwable failure) {
        String message = failure.getMessage();
        return StringUtils.hasText(message) ? message : failure.getClass().getName();
    }

    record ErrorResponseJson(ErrorJson error) {}

    record ErrorJson(int status, String message) {}

}
