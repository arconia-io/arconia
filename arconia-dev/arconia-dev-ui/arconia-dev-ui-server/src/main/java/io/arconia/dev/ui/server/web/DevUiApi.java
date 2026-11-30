package io.arconia.dev.ui.server.web;

import java.io.IOException;
import java.time.Duration;
import java.util.function.Consumer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import io.arconia.dev.ui.api.DevUiPage;
import io.arconia.dev.ui.server.logging.ApplicationLogs;
import io.arconia.dev.ui.server.web.DevUiJson.NavigationJson;
import io.arconia.dev.ui.server.web.DevUiJson.PageJson;

/**
 * The HTTP API the Dev UI frontend reads its data from.
 */
final class DevUiApi {

    /**
     * The path of the API, relative to the path of the Dev UI.
     */
    static final String PATH = "/api/";

    private final DevUiPages pages;

    private final DevUiLogs logs;

    private final DevUiApplication application;

    private final DevUiModules modules;

    private final DevUiPageContent content;

    private final DevUiModulesApi modulesApi;

    DevUiApi(DevUiPages pages, DevUiLogs logs, DevUiApplication application, DevUiModules modules, DevUiIcons icons) {
        this(pages, logs, application, modules, icons, DevUiModulesApi.DEFAULT_CARD_TIME_LIMIT);
    }

    DevUiApi(DevUiPages pages, DevUiLogs logs, DevUiApplication application, DevUiModules modules, DevUiIcons icons, Duration cardTimeLimit) {
        this.pages = pages;
        this.logs = logs;
        this.application = application;
        this.modules = modules;
        this.content = new DevUiPageContent(icons, logs);
        this.modulesApi = new DevUiModulesApi(modules, this.content, logs, cardTimeLimit);
    }

    /**
     * Writes the response for the given path, relative to the path of the Dev UI.
     */
    void write(String path, HttpServletRequest request, HttpServletResponse response) throws IOException {
        switch (DevUiAddress.of(path)) {
            case DevUiAddress.Navigation navigation ->
                    DevUiResponses.writeJson(response, HttpServletResponse.SC_OK, NavigationJson.of(this.pages, this.modules));
            case DevUiAddress.ApplicationLog log -> this.logs.write(DevUiApi::followApplicationLogs, response);
            case DevUiAddress.Page(String module, String page) when module != null ->
                    this.modulesApi.write(module, page, false, request, response);
            // The Modules page only exists when the application has modules.
            case DevUiAddress.Page(String module, String page) when page.equals(DevUiModules.PAGE_ID) && !this.modules.isEmpty() ->
                    this.modulesApi.writeModules(request, response);
            case DevUiAddress.Page(String module, String page) -> writePage(page, request, response);
            case DevUiAddress.Log(String module, String page) when module != null ->
                    this.modulesApi.write(module, page, true, request, response);
            case DevUiAddress.Log(String module, String id) -> {
                DevUiPage page = this.pages.find(id);
                if (page == null) {
                    this.logs.writeFailure("The page '%s' doesn't exist".formatted(id), response);
                } else {
                    this.content.writeLog(page, request.getParameter("card"), request.getParameter("item"), response);
                }
            }
            // An action must be a POST request. Any other method gets a "not found" response.
            case DevUiAddress.ApplicationAction action -> DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
            case DevUiAddress.PageAction action -> DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
            case DevUiAddress.ModuleAction action -> DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
            case null -> DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
        }
    }

    private static void followApplicationLogs(Consumer<String> lines) throws InterruptedException {
        ApplicationLogs.get().follow(line -> lines.accept(DevUiResponses.jsonMapper.writeValueAsString(line)));
    }

    /**
     * The content of a page is supplied by the library that contributes it. If that fails,
     * the failure is logged and returned to the frontend, which shows it instead of the page.
     */
    private void writePage(String id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        DevUiPage page = this.pages.find(id);
        if (page == null && !id.equals(DevUiPages.OVERVIEW_ID)) {
            DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "The page '%s' doesn't exist".formatted(id));
            return;
        }
        PageJson pageJson;
        try {
            if (page == null) {
                pageJson = PageJson.overview(application.overview(request), request.getContextPath(), icon -> icon);
            } else {
                pageJson = content.of(page, pages.icon(page), request);
            }
        } catch (RuntimeException | LinkageError ex) {
            DevUiResponses.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    DevUiPageContent.failure(id, (page != null) ? page.getTitle() : PageJson.OVERVIEW_TITLE, ex));
            return;
        }
        DevUiResponses.writeJson(response, HttpServletResponse.SC_OK, pageJson);
    }

}
