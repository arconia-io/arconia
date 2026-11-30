package io.arconia.dev.ui.server.web;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.Assert;

import io.arconia.dev.ui.api.Card;
import io.arconia.dev.ui.api.CardsPage;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiPage;
import io.arconia.dev.ui.api.LogItem;
import io.arconia.dev.ui.api.LogSource;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.server.web.DevUiJson.CardJson;
import io.arconia.dev.ui.server.web.DevUiJson.PageJson;
import io.arconia.dev.ui.server.web.DevUiJson.TableRowJson;

/**
 * Loads the content of a page. The content is supplied by the library that contributes the
 * page. Problems with it are reported in the application log, once per problem and not each
 * time the page is shown.
 */
final class DevUiPageContent {

    private static final Logger logger = LoggerFactory.getLogger(DevUiPageContent.class);

    private final DevUiIcons icons;

    private final DevUiLogs logs;

    private final Set<String> reportedProblems = ConcurrentHashMap.newKeySet();

    DevUiPageContent(DevUiIcons icons, DevUiLogs logs) {
        this.icons = icons;
        this.logs = logs;
    }

    /**
     * Returns the validated content of a page, with the given icon, which must be a known one.
     */
    PageJson of(DevUiPage page, String icon, HttpServletRequest request) {
        PageJson pageJson = PageJson.withContent(page, icon, request.getContextPath(), itemIcon -> itemIcon(page, itemIcon));
        check(page, pageJson);
        return pageJson;
    }

    /**
     * Validates the content of a page. Cards or rows with the same identifier make the page
     * fail, because a log or a row is looked up by the identifier of its card or row, and
     * only the first match would ever be found. Rows that don't have one cell per column are
     * shown as they are, with a warning.
     */
    private void check(DevUiPage page, PageJson pageJson) {
        Set<String> ids = new HashSet<>();
        if (pageJson.cards() != null) {
            for (CardJson card : pageJson.cards()) {
                Assert.state(ids.add(card.id()), () -> "There are several cards with the identifier '%s'".formatted(card.id()));
            }
        }
        if (pageJson.table() != null) {
            int columns = pageJson.table().columns().size();
            for (TableRowJson row : pageJson.table().rows()) {
                Assert.state(ids.add(row.id()), () -> "There are several rows with the identifier '%s'".formatted(row.id()));
                if (row.cells().size() != columns && this.reportedProblems.add("page " + page.getId() + "/cells")) {
                    logger.warn("The Dev UI page '{}' has rows that don't have one cell for each of its {} columns, such as the row '{}'",
                            page.getTitle(), columns, row.id());
                }
            }
        }
    }

    /**
     * The icon to show for a card or an item of a page. If the icon name doesn't exist in the
     * icon set, no icon is shown and a warning is logged.
     */
    private @Nullable String itemIcon(DevUiPage page, @Nullable String icon) {
        return knownIcon(icon, "page", page.getId(), page.getTitle(), "a card or an item");
    }

    /**
     * The icon to show for an item of a module card, with the same rules as for a page.
     */
    @Nullable String itemIcon(DevUiModule module, @Nullable String icon) {
        return knownIcon(icon, "module", module.getId(), module.getTitle(), "an item");
    }

    private @Nullable String knownIcon(@Nullable String icon, String ownerKind, String ownerId, String ownerTitle, String what) {
        if (icon == null || this.icons.has(icon)) {
            return icon;
        }
        if (this.reportedProblems.add(ownerKind + " " + ownerId + "/icon " + icon)) {
            logger.warn("The Dev UI {} '{}' has {} with the icon '{}', and there is no icon with that name", ownerKind, ownerTitle, what, icon);
        }
        return null;
    }

    /**
     * Follows the log of a card of a page and writes its lines to the response.
     * <p>
     * A log is identified by the identifier of its card and the label of its item. The cards
     * of the page are loaded again to find it, so no state is kept between requests. If the
     * log can't be followed, the reason is sent as a stream, because that is the only kind of
     * response the browser reads for a log request.
     */
    void writeLog(DevUiPage page, @Nullable String cardId, @Nullable String itemLabel, HttpServletResponse response) throws IOException {
        LogSource source;
        try {
            source = findLog(page, cardId, itemLabel);
        } catch (RuntimeException | LinkageError ex) {
            this.logs.writeFailure(failure(page.getId(), page.getTitle(), ex), response);
            return;
        }
        if (source == null) {
            this.logs.writeFailure("The page '%s' has no log '%s' for the card '%s'".formatted(page.getTitle(), itemLabel, cardId), response);
            return;
        }
        this.logs.write(source, response);
    }

    private static @Nullable LogSource findLog(DevUiPage page, @Nullable String cardId, @Nullable String itemLabel) {
        List<Card> cards = switch (page) {
            case CardsPage cardsPage -> cardsPage.getCards().get();
            case TablePage tablePage -> List.of();
        };
        return cards.stream()
                .filter(card -> card.getId().equals(cardId))
                .flatMap(card -> card.getItems().stream())
                .filter(item -> item instanceof LogItem && item.getLabel().equals(itemLabel))
                .map(item -> ((LogItem) item).getSource())
                .findFirst()
                .orElse(null);
    }

    /**
     * Failures include a class that is missing at run time, for example when a library is
     * used without one of its optional dependencies.
     */
    static String failure(String pageId, String pageTitle, Throwable failure) {
        logger.error("Cannot load the content of the Dev UI page '{}'", pageId, failure);
        return "Couldn't load the page '%s': %s".formatted(pageTitle, DevUiResponses.reason(failure));
    }

}
