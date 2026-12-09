package io.arconia.dev.ui.server.web;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import io.arconia.dev.ui.api.ActionItem;
import io.arconia.dev.ui.api.BadgeEmphasis;
import io.arconia.dev.ui.api.Card;
import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.CardWidth;
import io.arconia.dev.ui.api.CardsPage;
import io.arconia.dev.ui.api.DevUiPage;
import io.arconia.dev.ui.api.DevUiSection;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.LinkItem;
import io.arconia.dev.ui.api.LogItem;
import io.arconia.dev.ui.api.MappingItem;
import io.arconia.dev.ui.api.MappingItem.Mapping;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.api.Tag;
import io.arconia.dev.ui.server.web.DevUiApplication.Fact;
import io.arconia.dev.ui.server.web.DevUiApplication.Overview;

/**
 * The JSON that the Dev UI API returns. It is defined here, by these records, and not by the
 * types that libraries use to contribute pages. That way the contribution API can change
 * without changing what the frontend reads.
 */
final class DevUiJson {

    private DevUiJson() {}

    /**
     * Returns the content that a supplier returned, which must not be {@code null}. A page
     * with nothing to show must supply an empty list.
     */
    static <T> List<T> supplied(@Nullable List<T> content, String what) {
        Assert.state(content != null, () -> "The supplier of the %s returned null".formatted(what));
        return content;
    }

    private static @Nullable Integer filterColumn(TablePage page) {
        return (page.getFilterColumn() != null) ? page.getColumns().indexOf(page.getFilterColumn()) : null;
    }

    private static @Nullable Integer copyColumn(TablePage page) {
        return (page.getCopyColumn() != null) ? page.getColumns().indexOf(page.getCopyColumn()) : null;
    }

    /**
     * The entries of the navigation, in order. A page without a section is an entry of its
     * own, and a section is one entry with its pages. The Overview comes first, followed by
     * the Modules page when the application has modules.
     */
    record NavigationJson(List<NavigationEntryJson> navigation) {

        static NavigationJson of(DevUiPages pages, DevUiModules modules) {
            List<NavigationEntryJson> entries = new ArrayList<>();
            entries.add(new NavigationEntryJson(PageJson.overview(), null, null));
            if (!modules.isEmpty()) {
                entries.add(new NavigationEntryJson(PageJson.modules(), null, null));
            }
            Map<DevUiSection, List<PageJson>> sections = new HashMap<>();
            for (DevUiPage page : pages.all()) {
                PageJson pageJson = PageJson.of(page, pages.icon(page));
                DevUiSection section = page.getSection();
                if (section == null) {
                    entries.add(new NavigationEntryJson(pageJson, null, null));
                } else {
                    // The pages of a section are consecutive, so the section is listed at the
                    // position of its first page.
                    sections.computeIfAbsent(section, key -> {
                        List<PageJson> sectionPages = new ArrayList<>();
                        entries.add(new NavigationEntryJson(null, SectionJson.of(key), sectionPages));
                        return sectionPages;
                    }).add(pageJson);
                }
            }
            return new NavigationJson(entries);
        }

    }

    /**
     * An entry of the navigation: either a page, or a section with its pages.
     */
    record NavigationEntryJson(@Nullable PageJson page, @Nullable SectionJson section, @Nullable List<PageJson> pages) {}

    record PageJson(String id, String title, String type, String icon, @Nullable String cardWidth,
            @Nullable List<CardJson> cards, @Nullable ApplicationJson application, @Nullable TableJson table) {

        static final String OVERVIEW_TITLE = "Overview";

        /**
         * The Overview as listed in the navigation, without its content.
         */
        static PageJson overview() {
            return new PageJson(DevUiPages.OVERVIEW_ID, OVERVIEW_TITLE, "overview", "house", null, null, null, null);
        }

        /**
         * The Modules page as listed in the navigation, without its content.
         */
        static PageJson modules() {
            return new PageJson(DevUiModules.PAGE_ID, DevUiModules.PAGE_TITLE, "modules", DevUiModules.PAGE_ICON, null, null, null, null);
        }

        static PageJson overview(Overview overview, String contextPath, ItemIcons icons) {
            return new PageJson(DevUiPages.OVERVIEW_ID, OVERVIEW_TITLE, "overview", "house", null,
                    overview.cards().stream().map(card -> CardJson.of(card, contextPath, icons)).toList(),
                    new ApplicationJson(overview.name(), overview.version(), overview.startedAt(), overview.facts()), null);
        }

        /**
         * The page as listed in the navigation, without its content.
         */
        static PageJson of(DevUiPage page, String icon) {
            return new PageJson(page.getId(), page.getTitle(), type(page), icon, null, null, null, null);
        }

        /**
         * The card width of a page is only included when it is not the regular one.
         */
        private static @Nullable String cardWidth(CardsPage page) {
            return (page.getCardWidth() == CardWidth.REGULAR) ? null : page.getCardWidth().name().toLowerCase(Locale.ROOT);
        }

        static PageJson withContent(DevUiPage page, String icon, String contextPath, ItemIcons icons) {
            return switch (page) {
                case CardsPage cardsPage -> new PageJson(cardsPage.getId(), cardsPage.getTitle(), type(page), icon,
                        cardWidth(cardsPage), supplied(cardsPage.getCards().get(), "cards of the page").stream().map(card -> CardJson.of(card, contextPath, icons)).toList(),
                        null, null);
                case TablePage tablePage -> new PageJson(tablePage.getId(), tablePage.getTitle(), type(page), icon, null, null, null,
                        TableJson.of(tablePage, contextPath, icons));
            };
        }

        private static String type(DevUiPage page) {
            return switch (page) {
                case CardsPage cardsPage -> "cards";
                case TablePage tablePage -> "table";
            };
        }

    }

    /**
     * The section of the navigation a page is listed in.
     */
    record SectionJson(String id, String title, String icon) {

        static SectionJson of(DevUiSection section) {
            return new SectionJson(section.getId(), section.getTitle(), section.getIcon());
        }

    }

    /**
     * What the Overview shows above its cards.
     */
    record ApplicationJson(String name, @Nullable String version, String startedAt, List<Fact> facts) {}

    /**
     * The table of a page. Thousands of rows can offer the same list of options, so each
     * distinct list is stored once here, and a cell refers to its list by index.
     */
    record TableJson(List<String> columns, @Nullable Integer filterColumn, @Nullable Integer copyColumn,
            @Nullable List<List<String>> options, List<TableRowJson> rows) {

        static TableJson of(TablePage page, String contextPath, ItemIcons icons) {
            Map<List<String>, Integer> options = new LinkedHashMap<>();
            List<TableRowJson> rows = supplied(page.getRows().get(), "rows of the page").stream()
                    .map(row -> TableRowJson.of(row, page, contextPath, options, icons))
                    .toList();
            return new TableJson(page.getColumns(), DevUiJson.filterColumn(page), DevUiJson.copyColumn(page),
                    options.isEmpty() ? null : List.copyOf(options.keySet()), rows);
        }

    }

    /**
     * A row of a table. Its details start with the full text of the cells that are too long
     * to read in the table, except for the first column, which the table never truncates.
     * The details of the row itself come next, without their icons, which serve no purpose
     * in a column of labels. A secret is never repeated in the details.
     */
    record TableRowJson(String id, List<TableCellJson> cells, @Nullable String description, @Nullable List<InfoJson> details) {

        /**
         * The number of characters above which the text of a cell is also shown in full in
         * the details of its row.
         */
        static final int LONG_TEXT = 60;

        static TableRowJson of(TableRow row, TablePage page, String contextPath, Map<List<String>, Integer> options, ItemIcons icons) {
            List<String> columns = page.getColumns();
            List<InfoJson> details = new ArrayList<>();
            List<TableCell> cells = row.getCells();
            // The first column holds the subject of the row and is always shown in full, on as
            // many lines as needed, so its text is not repeated in the details. The same goes
            // for a text that one of the row's own details already shows in full.
            for (int index = 1; index < Math.min(cells.size(), columns.size()); index++) {
                TableCell cell = cells.get(index);
                boolean told = row.getDetails().stream().anyMatch(detail -> detail.getValues().contains(cell.text()));
                if (!(cell instanceof TableCell.Secret) && cell.text().length() > LONG_TEXT && !told) {
                    details.add(new InfoJson(columns.get(index), List.of(cell.text()), null, null));
                }
            }
            row.getDetails().forEach(detail -> details.add(InfoJson.of(detail, icon -> null)));
            return new TableRowJson(row.getId(), cells.stream().map(cell -> TableCellJson.of(cell, row, page, contextPath, options)).toList(),
                    row.getDescription(), details.isEmpty() ? null : details);
        }

    }

    /**
     * A cell of a row. A choice or a button cell names its action, and a choice cell also
     * refers to its list of options in the table by index. A page fails when a cell names an
     * action the page doesn't declare, because nothing could run it. A status cell includes
     * the level of its status.
     */
    record TableCellJson(String type, String text, @Nullable String action, @Nullable Integer options, @Nullable String level,
            @Nullable String emphasis, @Nullable String url, @Nullable Boolean code) {

        /**
         * The JSON of a cell depends on its kind. The switch is exhaustive, so a new kind of
         * cell must be handled here before the code compiles.
         */
        static TableCellJson of(TableCell cell, TableRow row, TablePage page, String contextPath, Map<List<String>, Integer> options) {
            return switch (cell) {
                case TableCell.Text text -> of("text", text.text());
                case TableCell.Secret secret -> of("secret", secret.text());
                // Plain text is the default, so only code is flagged.
                case TableCell.Code code -> new TableCellJson("text", code.text(), null, null, null, null, null, true);
                case TableCell.StatusBadge badge -> new TableCellJson("status", badge.text(), null, null,
                        badge.status().level().name().toLowerCase(Locale.ROOT), null, null, null);
                // A badge without emphasis leaves the emphasis out.
                case TableCell.Badge badge -> new TableCellJson("badge", badge.text(), null, null, null,
                        (badge.emphasis() == BadgeEmphasis.NONE) ? null : badge.emphasis().name().toLowerCase(Locale.ROOT), null, null);
                // A path of the application is relative to its context path, as for a card link.
                case TableCell.Link link -> new TableCellJson("link", link.text(), null, null, null, null,
                        link.url().startsWith("/") ? contextPath + link.url() : link.url(), null);
                case TableCell.Button button -> new TableCellJson("button", button.text(), declared(button.action(), "button", row, page),
                        null, null, null, null, null);
                case TableCell.Choice choice -> new TableCellJson("choice", choice.text(), declared(choice.action(), "choice", row, page),
                        options.computeIfAbsent(choice.options(), key -> options.size()), null, null, null, null);
            };
        }

        private static TableCellJson of(String type, String text) {
            return new TableCellJson(type, text, null, null, null, null, null, null);
        }

        private static String declared(String action, String what, TableRow row, TablePage page) {
            Assert.state(page.getActions().containsKey(action), () -> "The row '%s' offers a %s for the action '%s', which the page doesn't declare"
                    .formatted(row.getId(), what, action));
            return action;
        }

    }

    /**
     * A piece of information, as an item of a card or a detail of a row. Plain values are the
     * default, so only code values are flagged. An item without any value is shown with a
     * dash, which is not code.
     */
    record InfoJson(String label, List<String> values, @Nullable String icon, @Nullable Boolean code) {

        static final String NO_VALUE = "—";

        static InfoJson of(InfoItem item, ItemIcons icons) {
            boolean known = !item.getValues().isEmpty();
            return new InfoJson(item.getLabel(), known ? item.getValues() : List.of(NO_VALUE), icons.find(item.getIcon()),
                    (known && item.isCode()) ? true : null);
        }

    }

    /**
     * Resolves the icon to show for a card or an item: the icon it names, when that icon
     * exists.
     */
    @FunctionalInterface
    interface ItemIcons {

        @Nullable String find(@Nullable String icon);

    }

    record CardJson(String id, String title, @Nullable String description, @Nullable String icon, @Nullable String documentation,
            @Nullable String propertiesPrefix, @Nullable StatusJson status, @Nullable List<TagJson> tags, List<CardItemJson> items) {

        static CardJson of(Card card, String contextPath, ItemIcons icons) {
            return new CardJson(card.getId(), card.getTitle(), card.getDescription(), icons.find(card.getIcon()),
                    card.getDocumentation(), card.getPropertiesPrefix(), StatusJson.of(card.getStatus()),
                    card.getTags().isEmpty() ? null : card.getTags().stream().map(TagJson::of).toList(),
                    card.getItems().stream().map(item -> CardItemJson.of(item, contextPath, icons, null)).toList());
        }

    }

    /**
     * A tag of a card, with its description when it has one.
     */
    record TagJson(String text, @Nullable String description) {

        static TagJson of(Tag tag) {
            return new TagJson(tag.text(), tag.description());
        }

    }

    /**
     * A mapping from one value to another, such as a container port and the port of the
     * local machine it is published to.
     */
    record MappingJson(String from, String to) {

        static MappingJson of(Mapping mapping) {
            return new MappingJson(mapping.from(), mapping.to());
        }

    }

    record StatusJson(String text, String level) {

        static @Nullable StatusJson of(@Nullable Status status) {
            return (status != null) ? new StatusJson(status.text(), status.level().name().toLowerCase(Locale.ROOT)) : null;
        }

    }

    /**
     * An item of a card. A card of a page can have logs, which are looked up by page and
     * card, but no actions, because a cards page declares none. A module card is the
     * opposite: it can have actions, which the module declares, but no logs.
     */
    record CardItemJson(String type, String label, @Nullable List<String> values, @Nullable String url, @Nullable String icon,
            @Nullable Boolean code, @Nullable String action, @Nullable String message, @Nullable String description,
            @Nullable List<MappingJson> mappings, @Nullable String confirmation, @Nullable String confirmationTitle,
            @Nullable Integer collapseAfter) {

        CardItemJson(String type, String label, @Nullable List<String> values, @Nullable String url, @Nullable String icon,
                @Nullable Boolean code, @Nullable String action, @Nullable String message, @Nullable String description,
                @Nullable List<MappingJson> mappings) {
            this(type, label, values, url, icon, code, action, message, description, mappings, null, null, null);
        }

        static CardItemJson of(CardItem item, String contextPath, ItemIcons icons, @Nullable Set<String> moduleActions) {
            return switch (item) {
                case InfoItem infoItem -> {
                    InfoJson info = InfoJson.of(infoItem, icons);
                    yield new CardItemJson("info", info.label(), info.values(), null, info.icon(), info.code(), null, null, null, null);
                }
                // A path of the application is relative to its context path, which is only known
                // from a request. A link item only accepts a URL or a path that starts with a slash.
                case LinkItem linkItem -> new CardItemJson("link", linkItem.getLabel(), null,
                        linkItem.getUrl().startsWith("/") ? contextPath + linkItem.getUrl() : linkItem.getUrl(),
                        icons.find(linkItem.getIcon()), null, null, null, null, null);
                case MappingItem mappingItem -> new CardItemJson("mapping", mappingItem.getLabel(), null, null,
                        icons.find(mappingItem.getIcon()), null, null, null, mappingItem.getDescription(),
                        mappingItem.getMappings().stream().map(MappingJson::of).toList(), null, null, mappingItem.getCollapseAfter());
                case LogItem logItem -> {
                    Assert.state(moduleActions == null,
                            () -> "The item '%s' is a log, which only a card of a page can have".formatted(logItem.getLabel()));
                    yield new CardItemJson("log", logItem.getLabel(), null, null, null, null, null, null, null, null);
                }
                case ActionItem actionItem -> {
                    Assert.state(moduleActions != null, () -> "The item '%s' offers the action '%s', which only the card of a module can declare"
                            .formatted(actionItem.getLabel(), actionItem.getAction()));
                    Assert.state(moduleActions.contains(actionItem.getAction()),
                            () -> "The item '%s' offers the action '%s', which the module doesn't declare"
                                    .formatted(actionItem.getLabel(), actionItem.getAction()));
                    yield new CardItemJson("action", actionItem.getLabel(), null, null, icons.find(actionItem.getIcon()), null,
                            actionItem.getAction(), actionItem.getMessage(), null, null, actionItem.getConfirmation(),
                            actionItem.getConfirmationTitle(), null);
                }
            };
        }

    }

    /**
     * The Modules page.
     */
    record ModulesJson(String id, String title, String type, String icon, List<ModuleJson> modules) {}

    /**
     * A module. As a card, it includes its content or the reason the content could not be
     * loaded. As the header above one of its pages, it includes neither.
     */
    record ModuleJson(String id, String title, @Nullable String description, String icon, @Nullable String documentation,
            @Nullable String propertiesPrefix, List<LibraryJson> libraries, List<ModulePageJson.LinkJson> pages,
            @Nullable StatusJson status, @Nullable List<CardItemJson> items, @Nullable String error) {}

    /**
     * A library a module builds on, with its version when it is known.
     */
    record LibraryJson(String name, @Nullable String version) {}

    /**
     * A page of a module, with the module it belongs to.
     */
    record ModulePageJson(ModuleJson module, PageJson page) {

        /**
         * The link to a page of a module.
         */
        record LinkJson(String id, String title, String icon, @Nullable Integer count) {}

    }

}
