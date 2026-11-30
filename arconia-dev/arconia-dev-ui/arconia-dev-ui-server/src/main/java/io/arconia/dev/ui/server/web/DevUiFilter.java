package io.arconia.dev.ui.server.web;

import java.io.IOException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.FilterChain;
import jakarta.servlet.Servlet;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.util.Assert;
import org.springframework.web.filter.OncePerRequestFilter;

import io.arconia.core.annotations.Internal;
import io.arconia.dev.ui.server.web.DevUiAccess.Rejection;

/**
 * The entry point of the Dev UI. It rejects the requests the Dev UI doesn't accept and passes
 * the accepted ones to the servlet that serves the Dev UI.
 * <p>
 * An accepted request goes straight to the servlet and skips the filters that come after this
 * one. That keeps the Dev UI available whatever the application does with its requests:
 * Spring Security asking for a login, a filter resolving the current tenant, or any other
 * filter of the application that would reject a request it doesn't recognize.
 */
@Internal
public final class DevUiFilter extends OncePerRequestFilter {

    private static final Logger logger = LoggerFactory.getLogger(DevUiFilter.class);

    private static final int MAX_REPORTED_REJECTIONS = 50;

    private static final String CONTENT_TYPE_OPTIONS_HEADER = "X-Content-Type-Options";

    private final Set<Rejection> reportedRejections = ConcurrentHashMap.newKeySet();

    private final Servlet servlet;

    private final DevUiAccess access;

    public DevUiFilter(Servlet servlet, DevUiAccess access) {
        Assert.notNull(servlet, "servlet cannot be null");
        Assert.notNull(access, "access cannot be null");
        this.servlet = servlet;
        this.access = access;
    }

    /**
     * A request that reaches the Dev UI as the error page of another request, or again after
     * asynchronous handling, goes through the same checks.
     */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws IOException {
        // Make the browser treat every response as the type it declares, so that a response
        // that echoes part of the request is never interpreted as a page.
        response.setHeader(CONTENT_TYPE_OPTIONS_HEADER, "nosniff");
        Rejection rejection = access.rejection(request);
        if (rejection != null) {
            warnAbout(rejection);
            String message = (rejection.kind() == Rejection.Kind.ORIGIN) ? "The Dev UI only accepts requests sent by its own pages"
                    : "The Dev UI only accepts requests for the local machine";
            DevUiResponses.writeStatus(request, response, HttpServletResponse.SC_FORBIDDEN, message);
            return;
        }
        if (!HttpMethod.GET.matches(request.getMethod()) && !HttpMethod.HEAD.matches(request.getMethod())) {
            Rejection writeRejection = this.access.writeRejection(request);
            if (writeRejection != null) {
                warnAbout(writeRejection);
                DevUiResponses.writeStatus(request, response, HttpServletResponse.SC_FORBIDDEN,
                        "The Dev UI only accepts a mutating request from the Dev UI itself");
                return;
            }
        }
        try {
            // The container has already matched the request to the servlet, so the servlet sees
            // the same request it would see after the remaining filters.
            this.servlet.service(request, response);
        } catch (IOException ex) {
            // The response could not be written. This happens when the browser goes away before
            // receiving all of it, for example when the developer moves to another page. It
            // doesn't deserve a line in the application log.
            logger.debug("The response to the Dev UI request '{}' could not be written", request.getRequestURI(), ex);
            if (!response.isCommitted()) {
                response.reset();
                response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
            }
        } catch (ServletException | RuntimeException | LinkageError ex) {
            // A failure that escapes this filter would be handled by the application, which
            // would respond with its own error page or ask for a login.
            logger.error("The Dev UI failed to handle the request '{}'", request.getRequestURI(), ex);
            if (!response.isCommitted()) {
                response.reset();
                DevUiResponses.writeStatus(request, response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                        "The Dev UI failed to handle the request. See the application log for the reason.");
            }
        }
    }

    /**
     * Warns once for each rejected host, client, or kind of request, so that a web page
     * sending requests in a loop can't fill the application log.
     */
    private void warnAbout(Rejection rejection) {
        if (this.reportedRejections.size() < MAX_REPORTED_REJECTIONS && this.reportedRejections.add(rejection)) {
            logger.warn("Rejected a Dev UI request: {}", rejection.message());
        }
    }

}
