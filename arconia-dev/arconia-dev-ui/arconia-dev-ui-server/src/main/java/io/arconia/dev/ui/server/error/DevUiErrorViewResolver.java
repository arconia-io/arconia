package io.arconia.dev.ui.server.error;

import java.util.List;
import java.util.Map;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfigurationPackages;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorViewResolver;
import org.springframework.boot.webmvc.error.ErrorAttributes;
import org.springframework.context.ApplicationContext;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.servlet.ModelAndView;

import io.arconia.core.annotations.Internal;
import io.arconia.dev.ui.server.error.ApplicationEndpoints.Endpoint;
import io.arconia.dev.ui.server.web.DevUiAccess;

/**
 * Shows the welcome page and the error pages of the Dev UI instead of the Spring Boot
 * whitelabel error page, and only instead of that page.
 * <p>
 * When a browser request fails, Spring Boot asks the error view resolvers for a page, and
 * falls back to the whitelabel error page when none of them has one. This resolver takes
 * that place. It asks the other resolvers first and only returns a page when none of them
 * does, so an error page of the application always wins. It also only returns a page when
 * the application would otherwise show the whitelabel error page. Spring Boot doesn't define
 * that page when the application turns it off or has its own error template.
 * <p>
 * The pages are only shown for requests the Dev UI accepts, because the page for a failed
 * request includes its stack trace.
 */
@Internal
public final class DevUiErrorViewResolver implements ErrorViewResolver, Ordered {

    /**
     * The name of the view Spring Boot falls back to, which is the whitelabel error page
     * unless the application defines its own.
     */
    private static final String ERROR_VIEW = "error";

    private final ApplicationContext applicationContext;

    private final ObjectProvider<ErrorViewResolver> errorViewResolvers;

    private final ObjectProvider<ErrorAttributes> errorAttributes;

    private final DevUiAccess access;

    public DevUiErrorViewResolver(ApplicationContext applicationContext, ObjectProvider<ErrorViewResolver> errorViewResolvers,
            ObjectProvider<ErrorAttributes> errorAttributes, DevUiAccess access
    ) {
        this.applicationContext = applicationContext;
        this.errorViewResolvers = errorViewResolvers;
        this.errorAttributes = errorAttributes;
        this.access = access;
    }

    @Override
    public @Nullable ModelAndView resolveErrorView(HttpServletRequest request, HttpStatus status, Map<String, Object> model) {
        if (!access.accepts(request) || !isWhitelabelErrorPageInUse() || hasErrorPageOfItsOwn(request, status, model)) {
            return null;
        }
        String contextPath = request.getContextPath();
        String path = path(request);
        if (request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI) == null) {
            // No request was forwarded to the error path: it was requested directly.
            return new ModelAndView(DevUiErrorPage.nothingFailed(path, contextPath));
        }
        if (status != HttpStatus.NOT_FOUND) {
            return new ModelAndView(DevUiErrorPage.error(status, request.getMethod(), path, exception(request), applicationPackages(), contextPath));
        }
        List<Endpoint> endpoints = ApplicationEndpoints.find(applicationContext);
        return new ModelAndView(path.equals("/") ? DevUiErrorPage.welcome(endpoints, contextPath)
                : DevUiErrorPage.notFound(path, endpoints, contextPath));
    }

    /**
     * Checks the view itself, not its declared type. The declared type doesn't reveal where
     * the view comes from until the view has been created, for example with lazy
     * initialization.
     */
    private boolean isWhitelabelErrorPageInUse() {
        if (!applicationContext.containsBean(ERROR_VIEW)) {
            return false;
        }
        Class<?> type = applicationContext.getBean(ERROR_VIEW).getClass();
        return ErrorMvcAutoConfiguration.class.equals(type.getEnclosingClass());
    }

    /**
     * Whether another resolver has a page for the error. If so, that resolver shows it when
     * Spring Boot calls it.
     */
    private boolean hasErrorPageOfItsOwn(HttpServletRequest request, HttpStatus status, Map<String, Object> model) {
        return errorViewResolvers.orderedStream()
                .filter(resolver -> resolver != this)
                .anyMatch(resolver -> resolver.resolveErrorView(request, status, model) != null);
    }

    /**
     * The path that was originally requested, without the context path of the application.
     * While an error is being handled, the request itself points at the error path.
     */
    private static String path(HttpServletRequest request) {
        Object errorPath = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        String path = (errorPath != null) ? errorPath.toString() : request.getRequestURI();
        String contextPath = request.getContextPath();
        if (!contextPath.isEmpty() && path.startsWith(contextPath)) {
            path = path.substring(contextPath.length());
        }
        return path.isEmpty() ? "/" : path;
    }

    /**
     * The packages of the application, used to distinguish its frames from library frames in
     * a stack trace.
     */
    private List<String> applicationPackages() {
        return AutoConfigurationPackages.has(applicationContext) ? AutoConfigurationPackages.get(applicationContext) : List.of();
    }

    private @Nullable Throwable exception(HttpServletRequest request) {
        ErrorAttributes errorAttributes = this.errorAttributes.getIfAvailable();
        return (errorAttributes != null) ? errorAttributes.getError(new ServletWebRequest(request)) : null;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE - 10;
    }

}
