package io.arconia.dev.ui.server.web;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.ModulePage;
import io.arconia.dev.ui.api.DevUiPage;
import io.arconia.dev.ui.server.web.DevUiJson.CardItemJson;
import io.arconia.dev.ui.server.web.DevUiJson.LibraryJson;
import io.arconia.dev.ui.server.web.DevUiJson.ModuleJson;
import io.arconia.dev.ui.server.web.DevUiJson.ModulePageJson;
import io.arconia.dev.ui.server.web.DevUiJson.ModulesJson;
import io.arconia.dev.ui.server.web.DevUiJson.PageJson;
import io.arconia.dev.ui.server.web.DevUiJson.StatusJson;

/**
 * The part of the Dev UI HTTP API that serves the modules: the page with a card for each
 * module, and the pages of each module.
 * <p>
 * The content of each module is loaded separately, so that a failing module doesn't affect
 * the others. Its card shows the failure, next to the cards of the other modules.
 */
final class DevUiModulesApi {

    private static final Logger logger = LoggerFactory.getLogger(DevUiModulesApi.class);

    /**
     * How long the Modules page waits for the cards.
     */
    static final Duration DEFAULT_CARD_TIME_LIMIT = Duration.ofSeconds(3);

    private static final StatusJson TOOK_TOO_LONG = new StatusJson("Took too long", "neutral");

    private final DevUiModules modules;

    private final DevUiPageContent content;

    private final DevUiLogs logs;

    private final Duration cardTimeLimit;

    DevUiModulesApi(DevUiModules modules, DevUiPageContent content, DevUiLogs logs, Duration cardTimeLimit) {
        this.modules = modules;
        this.content = content;
        this.logs = logs;
        this.cardTimeLimit = cardTimeLimit;
    }

    /**
     * Writes the Modules page, with the card of each module.
     * <p>
     * Loading the content of a card can take long, for example when the module queries a
     * database that doesn't respond. The cards are loaded in parallel, each on its own
     * thread, and the page waits for all of them up to a time limit. A card that isn't ready
     * by then shows that it took too long, and the others are shown. Nothing is kept between
     * requests: every request loads every card again. The work of a late card is left to
     * finish on its own, because interrupting it could break something it uses, such as a
     * connection of the application.
     */
    void writeModules(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String contextPath = request.getContextPath();
        List<DevUiModule> all = this.modules.all();
        List<FutureTask<ModuleJson>> loading = new ArrayList<>();
        for (DevUiModule module : all) {
            FutureTask<ModuleJson> card = new FutureTask<>(() -> card(module, contextPath));
            Thread.ofVirtual().name("arconia-dev-ui-module-" + module.getId()).start(card);
            loading.add(card);
        }
        long deadline = System.nanoTime() + this.cardTimeLimit.toNanos();
        List<ModuleJson> cards = new ArrayList<>();
        for (int index = 0; index < all.size(); index++) {
            cards.add(awaited(all.get(index), loading.get(index), deadline));
        }
        DevUiResponses.writeJson(response, HttpServletResponse.SC_OK, new ModulesJson(DevUiModules.PAGE_ID, DevUiModules.PAGE_TITLE,
                "modules", DevUiModules.PAGE_ICON, cards));
    }

    /**
     * Returns the card of a module once it is loaded. If it isn't loaded by the deadline,
     * returns a placeholder instead: the description of the module and the links to its
     * pages, which are loaded separately.
     */
    private ModuleJson awaited(DevUiModule module, FutureTask<ModuleJson> card, long deadline) {
        try {
            return card.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (TimeoutException ex) {
            return moduleJson(module, false, TOOK_TOO_LONG, List.of(), null);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return moduleJson(module, false, TOOK_TOO_LONG, List.of(), null);
        } catch (ExecutionException ex) {
            return failed(module, (ex.getCause() != null) ? ex.getCause() : ex);
        }
    }

    private ModuleJson failed(DevUiModule module, Throwable failure) {
        logger.error("Cannot load the content of the Dev UI module '{}'", module.getId(), failure);
        return moduleJson(module, false, null, null, "Couldn't load the module '%s': %s".formatted(module.getTitle(), DevUiResponses.reason(failure)));
    }

    /**
     * Writes a page of a module, or the log of one of its cards.
     */
    void write(String moduleId, String pageId, boolean log, HttpServletRequest request, HttpServletResponse response) throws IOException {
        DevUiModule module = this.modules.find(moduleId);
        DevUiPage page = (module != null) ? DevUiModules.findPage(module, pageId) : null;
        if (module == null || page == null) {
            String problem = (module == null) ? "The module '%s' doesn't exist".formatted(moduleId)
                    : "The module '%s' has no page '%s'".formatted(module.getTitle(), pageId);
            if (log) {
                this.logs.writeFailure(problem, response);
            } else {
                DevUiResponses.writeError(response, HttpServletResponse.SC_NOT_FOUND, problem);
            }
            return;
        }
        if (log) {
            this.content.writeLog(page, request.getParameter("card"), request.getParameter("item"), response);
            return;
        }
        writePage(module, page, request, response);
    }

    /**
     * A page of a module is returned together with what the frontend shows above it: the
     * module it belongs to and the other pages of that module, for switching between them.
     */
    private void writePage(DevUiModule module, DevUiPage page, HttpServletRequest request, HttpServletResponse response) throws IOException {
        PageJson pageJson;
        try {
            pageJson = this.content.of(page, this.modules.icon(page), request);
        } catch (RuntimeException | LinkageError ex) {
            DevUiResponses.writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    DevUiPageContent.failure(module.getId() + "/" + page.getId(), page.getTitle(), ex));
            return;
        }
        DevUiResponses.writeJson(response, HttpServletResponse.SC_OK,
                new ModulePageJson(moduleJson(module, false, null, null, null), pageJson));
    }

    /**
     * The card of a module. If the module fails to supply its content, the card shows the
     * reason instead, and the failure is reported in the application log.
     */
    private ModuleJson card(DevUiModule module, String contextPath) {
        try {
            StatusJson status = StatusJson.of(module.getStatus().get());
            List<CardItemJson> items = DevUiJson.supplied(module.getItems().get(), "items of the module").stream()
                    .map(item -> CardItemJson.of(item, contextPath, icon -> this.content.itemIcon(module, icon), module.getActions().keySet()))
                    .toList();
            return moduleJson(module, true, status, items, null);
        } catch (RuntimeException | LinkageError ex) {
            return failed(module, ex);
        }
    }

    /**
     * The JSON for a module: the description that every response includes, plus what this
     * response adds, which is the status and the items of the card, or the reason they could
     * not be loaded. The page links include their counts when {@code counted} is set.
     */
    private ModuleJson moduleJson(DevUiModule module, boolean counted, @Nullable StatusJson status, @Nullable List<CardItemJson> items, @Nullable String error) {
        return new ModuleJson(module.getId(), module.getTitle(), module.getDescription(), this.modules.icon(module),
                module.getDocumentation(), module.getPropertiesPrefix(), libraries(module), pages(module, counted), status, items, error);
    }

    private List<LibraryJson> libraries(DevUiModule module) {
        return module.getLibraries().stream().map(library -> new LibraryJson(library.name(), this.modules.version(library))).toList();
    }

    /**
     * The links to the pages of a module, with their counts when {@code counted} is set.
     */
    private List<ModulePageJson.LinkJson> pages(DevUiModule module, boolean counted) {
        List<ModulePageJson.LinkJson> pages = new ArrayList<>();
        for (ModulePage modulePage : module.getPages()) {
            DevUiPage page = modulePage.page();
            Supplier<Integer> count = modulePage.count();
            pages.add(new ModulePageJson.LinkJson(page.getId(), page.getTitle(), this.modules.icon(page),
                    (counted && count != null) ? count.get() : null));
        }
        return pages;
    }

}
