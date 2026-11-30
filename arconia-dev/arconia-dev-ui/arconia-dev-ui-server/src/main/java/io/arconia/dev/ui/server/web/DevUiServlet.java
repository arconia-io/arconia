package io.arconia.dev.ui.server.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.function.Supplier;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Internal;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiPage;

/**
 * Serves the Dev UI.
 */
@Internal
public final class DevUiServlet extends HttpServlet {

    /**
     * The path of the Dev UI, relative to the context path of the application.
     */
    public static final String BASE_PATH = "/a/dev";

    /**
     * The path of the pages, relative to the path of the Dev UI. The frontend renders the
     * page itself, so the same HTML page is served for all of them.
     */
    private static final String PAGES_PATH = "/pages/";

    /**
     * The API response header that carries the start time of the application.
     */
    static final String STARTED_AT_HEADER = "Arconia-Dev-UI-Started-At";

    private static final String SHELL_CONTENT_TYPE = new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8).toString();

    private static final String CONTENT_SECURITY_POLICY_HEADER = "Content-Security-Policy";

    private static final Logger logger = LoggerFactory.getLogger(DevUiServlet.class);

    private final Supplier<? extends Collection<DevUiPage>> pages;

    private final Supplier<? extends Collection<DevUiModule>> modules;

    private final DevUiLogs logs;

    private final DevUiApplication application;

    private @Nullable DevUiApi api;

    private @Nullable DevUiActions actions;

    private byte @Nullable [] shell;

    /**
     * The pages and the modules are supplied when the servlet is initialized, not when it is
     * created. The web server creates the servlet before the beans of the application, and
     * resolving the pages and the modules that early would create those beans too soon.
     */
    public DevUiServlet(
            Supplier<? extends Collection<DevUiPage>> pages,
            Supplier<? extends Collection<DevUiModule>> modules,
            DevUiLogs logs,
            DevUiApplication application
    ) {
        Assert.notNull(pages, "pages cannot be null");
        Assert.notNull(modules, "modules cannot be null");
        Assert.notNull(logs, "logs cannot be null");
        Assert.notNull(application, "application cannot be null");
        this.pages = pages;
        this.modules = modules;
        this.logs = logs;
        this.application = application;
    }

    /**
     * Prepares what the Dev UI serves, once the context path of the application is known.
     * <p>
     * If that fails, for example because a frontend library is missing from the class path,
     * the Dev UI is unavailable and reports it in the application log and to the browser. It
     * must not prevent the application from starting.
     */
    @Override
    public void init() {
        try {
            String basePath = getServletContext().getContextPath() + BASE_PATH;
            DevUiImportMap importMap = DevUiImportMap.load();
            DevUiIcons icons = new DevUiIcons(importMap);
            this.shell = DevUiShell.render(basePath, importMap, icons, this.application);
            DevUiPages devUiPages = new DevUiPages(this.pages.get(), icons);
            DevUiModules devUiModules = new DevUiModules(this.modules.get(), icons);
            this.actions = new DevUiActions(devUiPages, this.application, devUiModules);
            this.api = new DevUiApi(devUiPages, this.logs, this.application, devUiModules, icons);
        } catch (RuntimeException | LinkageError ex) {
            logger.warn("The Dev UI is not available because it could not be initialized. The application is not affected.", ex);
        }
    }

    @Override
    protected void service(HttpServletRequest request, HttpServletResponse response) throws IOException {
        DevUiApi api = this.api;
        DevUiActions actions = this.actions;
        byte[] shell = this.shell;
        if (api == null || actions == null || shell == null) {
            DevUiResponses.writeStatus(request, response, HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "The Dev UI is not available. See the application log for the reason.");
            return;
        }
        String method = request.getMethod();
        boolean get = HttpMethod.GET.matches(method);
        String path = request.getPathInfo();
        if (HttpMethod.POST.matches(method) && path != null && DevUiActions.handles(path)) {
            // Anything that changes the application is requested with a POST.
            response.setHeader(STARTED_AT_HEADER, String.valueOf(this.application.startedAt()));
            actions.perform(path, request, response);
            return;
        }
        if (!get && !HttpMethod.HEAD.matches(method)) {
            response.setHeader(HttpHeaders.ALLOW, HttpMethod.GET + ", " + HttpMethod.HEAD);
            DevUiResponses.writeStatus(request, response, HttpServletResponse.SC_METHOD_NOT_ALLOWED, "Method Not Allowed");
            return;
        }
        if (path == null) {
            // The frontend resolves its pages against the Dev UI path with a trailing slash.
            response.sendRedirect(request.getContextPath() + BASE_PATH + "/");
            return;
        }
        if (path.equals("/") || path.startsWith(PAGES_PATH)) {
            writeShell(shell, HttpServletResponse.SC_OK, response);
            return;
        }
        if (path.startsWith(DevUiApi.PATH)) {
            if (!get) {
                // A HEAD request returns no body, so it must not load a page or follow a log.
                response.setHeader(HttpHeaders.ALLOW, HttpMethod.GET.name());
                DevUiResponses.writeError(response, HttpServletResponse.SC_METHOD_NOT_ALLOWED, "Method Not Allowed");
                return;
            }
            // Every response lets the frontend detect that the application was restarted.
            response.setHeader(STARTED_AT_HEADER, String.valueOf(this.application.startedAt()));
            api.write(path, request, response);
            return;
        }
        if (path.startsWith(DevUiStaticResources.PATH) || path.startsWith(DevUiStaticResources.LIBRARIES_PATH)) {
            DevUiStaticResources.write(path, request, response);
            return;
        }
        if (get && !isFile(path)) {
            // Someone typed or followed an address that doesn't exist. The Dev UI shows its own
            // not-found page, with its navigation as the way back.
            writeShell(shell, HttpServletResponse.SC_NOT_FOUND, response);
            return;
        }
        DevUiResponses.writeStatus(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
    }

    /**
     * Whether the path points to a file that a page loads, as opposed to a page.
     */
    private static boolean isFile(String path) {
        return path.substring(path.lastIndexOf('/') + 1).contains(".");
    }

    private static void writeShell(byte[] shell, int status, HttpServletResponse response) throws IOException {
        response.setStatus(status);
        response.setContentType(SHELL_CONTENT_TYPE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noCache().getHeaderValue());
        // No page may embed the Dev UI in a frame, where it could trick the developer into clicking.
        response.setHeader(CONTENT_SECURITY_POLICY_HEADER, "frame-ancestors 'none'");
        response.setContentLength(shell.length);
        response.getOutputStream().write(shell);
    }

}
