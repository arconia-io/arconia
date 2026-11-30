package io.arconia.dev.ui.server.web;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiPage;
import io.arconia.dev.ui.api.RowAction;
import io.arconia.dev.ui.api.TablePage;

/**
 * The part of the Dev UI HTTP API that changes something in the application: the actions of
 * the Dev UI itself, such as restarting the application, and the actions that pages and
 * modules declare.
 * <p>
 * A request for a page action carries JSON with the target of the action and a value. Both
 * come from the request, so the action must validate them.
 */
final class DevUiActions {

    private static final String RESTART = "restart";

    /**
     * The maximum size, in bytes, of an action request.
     */
    static final int MAX_REQUEST_SIZE = 16 * 1024;

    private static final Logger logger = LoggerFactory.getLogger(DevUiActions.class);

    private final DevUiPages pages;

    private final DevUiApplication application;

    private final DevUiModules modules;

    DevUiActions(DevUiPages pages, DevUiApplication application, DevUiModules modules) {
        this.pages = pages;
        this.application = application;
        this.modules = modules;
    }

    /**
     * Whether the path, relative to the path of the Dev UI, is the path of an action.
     */
    static boolean handles(String path) {
        DevUiAddress address = DevUiAddress.of(path);
        return address instanceof DevUiAddress.ApplicationAction || address instanceof DevUiAddress.PageAction
                || address instanceof DevUiAddress.ModuleAction;
    }

    /**
     * Performs the action at the given path, relative to the path of the Dev UI. The filter
     * has already checked that the request comes from the Dev UI itself.
     */
    void perform(String path, HttpServletRequest request, HttpServletResponse response) throws IOException {
        switch (DevUiAddress.of(path)) {
            case DevUiAddress.ApplicationAction(String action) when action.equals(RESTART) -> restart(response);
            case DevUiAddress.ApplicationAction action -> DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
            case DevUiAddress.ModuleAction(String moduleId, String action) -> {
                DevUiModule module = find(moduleId, response);
                if (module != null) {
                    performOnModule(module, action, response);
                }
            }
            case DevUiAddress.PageAction(String moduleId, String pageId, String action) when moduleId != null -> {
                DevUiModule module = find(moduleId, response);
                if (module == null) {
                    return;
                }
                DevUiPage page = DevUiModules.findPage(module, pageId);
                if (page == null) {
                    DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND,
                            "The module '%s' has no page '%s'".formatted(module.getTitle(), pageId));
                    return;
                }
                performOnPage(page, action, request, response);
            }
            case DevUiAddress.PageAction(String moduleId, String pageId, String action) -> {
                DevUiPage page = this.pages.find(pageId);
                if (page == null) {
                    DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "The page '%s' doesn't exist".formatted(pageId));
                    return;
                }
                performOnPage(page, action, request, response);
            }
            // Everything else is read-only and requested with a GET.
            case DevUiAddress.Navigation navigation -> DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
            case DevUiAddress.ApplicationLog log -> DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
            case DevUiAddress.Page page -> DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
            case DevUiAddress.Log log -> DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
            case null -> DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "Not Found");
        }
    }

    private @Nullable DevUiModule find(String moduleId, HttpServletResponse response) throws IOException {
        DevUiModule module = this.modules.find(moduleId);
        if (module == null) {
            DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, "The module '%s' doesn't exist".formatted(moduleId));
        }
        return module;
    }

    private void restart(HttpServletResponse response) throws IOException {
        if (!this.application.canRestart()) {
            DevUiResponses.writeError(response, HttpServletResponse.SC_CONFLICT,
                    "Can't restart your application: Spring Boot DevTools is missing or its restart support is turned off");
            return;
        }
        logger.info("Restarting the application (requested from the Dev UI)");
        this.application.restart();
        DevUiResponses.writeJson(response, HttpServletResponse.SC_ACCEPTED, Map.of());
    }

    /**
     * Performs an action that a module declares for its card. Such an action takes no input.
     */
    private void performOnModule(DevUiModule module, String actionName, HttpServletResponse response) throws IOException {
        Runnable action = module.getActions().get(actionName);
        if (action == null) {
            DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND,
                    "The module '%s' has no action '%s'".formatted(module.getTitle(), actionName));
            return;
        }
        perform(action, actionName, "module", module.getId(), module.getTitle(), response);
    }

    /**
     * Performs an action that a page declares. The action is looked up before the request
     * body is read, so that the body of a request for an unknown action is never read.
     */
    private void performOnPage(DevUiPage page, String actionName, HttpServletRequest request, HttpServletResponse response) throws IOException {
        RowAction action = (page instanceof TablePage tablePage) ? tablePage.getActions().get(actionName) : null;
        if (action == null) {
            DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND,
                    "The page '%s' has no action '%s'".formatted(page.getTitle(), actionName));
            return;
        }
        if (!isJson(request.getContentType())) {
            DevUiResponses.writeError(response, HttpServletResponse.SC_UNSUPPORTED_MEDIA_TYPE, "An action request must be JSON");
            return;
        }
        byte[] content = read(request);
        if (content == null) {
            DevUiResponses.writeError(response, HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE,
                    "An action request can be at most %d bytes".formatted(MAX_REQUEST_SIZE));
            return;
        }
        ActionRequestJson actionRequest = parse(content);
        if (actionRequest == null || !StringUtils.hasText(actionRequest.target()) || actionRequest.value() == null) {
            DevUiResponses.writeError(response, HttpServletResponse.SC_BAD_REQUEST,
                    "An action request must be a JSON object with a 'target' and a 'value'");
            return;
        }
        String target = actionRequest.target();
        String value = actionRequest.value();
        perform(() -> action.perform(target, value), actionName, "page", page.getId(), page.getTitle(), response);
    }

    /**
     * Performs an action and writes the response for its outcome. When the action rejects its
     * input, the message is returned for the developer to read. The names logged with a
     * failure are those the action was looked up by, not the raw values from the request.
     */
    private static void perform(Runnable action, String actionName, String ownerKind, String ownerId, String ownerTitle,
            HttpServletResponse response) throws IOException {
        try {
            action.run();
        } catch (IllegalArgumentException ex) {
            DevUiResponses.writeError(response, HttpServletResponse.SC_BAD_REQUEST,
                    StringUtils.hasText(ex.getMessage()) ? ex.getMessage() : "The %s '%s' doesn't accept the value".formatted(ownerKind, ownerTitle));
            return;
        } catch (RuntimeException | LinkageError ex) {
            logger.error("The action '{}' of the Dev UI {} '{}' failed", actionName, ownerKind, ownerId, ex);
            DevUiResponses.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "The action '%s' of the %s '%s' failed: %s".formatted(actionName, ownerKind, ownerTitle, DevUiResponses.reason(ex)));
            return;
        }
        response.setStatus(HttpServletResponse.SC_NO_CONTENT);
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue());
    }

    private static boolean isJson(@Nullable String contentType) {
        if (contentType == null) {
            return false;
        }
        try {
            return MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(contentType));
        } catch (InvalidMediaTypeException ex) {
            return false;
        }
    }

    /**
     * Reads the body of the request, or returns {@code null} when it is larger than an action
     * request may be. Nothing beyond that limit is read, whatever length the request declares.
     */
    private static byte @Nullable [] read(HttpServletRequest request) throws IOException {
        if (request.getContentLengthLong() > MAX_REQUEST_SIZE) {
            return null;
        }
        InputStream input = request.getInputStream();
        byte[] content = input.readNBytes(MAX_REQUEST_SIZE + 1);
        return (content.length <= MAX_REQUEST_SIZE) ? content : null;
    }

    private static @Nullable ActionRequestJson parse(byte[] content) {
        try {
            return DevUiResponses.jsonMapper.readValue(content, ActionRequestJson.class);
        } catch (JacksonException ex) {
            return null;
        }
    }

    /**
     * The body of a page action request: the identifier of the target, such as a row, and the
     * value the developer chose.
     */
    record ActionRequestJson(@Nullable String target, @Nullable String value) {}

}
