package io.arconia.dev.ui.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * A technology the application uses, such as its caches or its database migrations, shown as a
 * card on the Modules page of the Dev UI.
 * <p>
 * A module describes itself with a title, a description, and a link to its documentation. Each
 * time the Modules page is shown, it supplies what is worth knowing about it in this
 * application: a status and a few items. It can have its own pages, which the card links to and
 * which are shown under the module instead of in the Dev UI navigation, and actions, which the
 * developer runs from the card.
 * <p>
 * A module deserves a card when it has something to show about the running application. One
 * that only shows that a library is present is better left out.
 */
@Incubating
public final class DevUiModule {

    private static final String DEFAULT_ICON = "package";

    private final String id;

    private final String title;

    @Nullable
    private final String description;

    private final String icon;

    private final int order;

    @Nullable
    private final String documentation;

    @Nullable
    private final String propertiesPrefix;

    private final List<Library> libraries;

    private final Supplier<@Nullable Status> status;

    private final Supplier<List<CardItem>> items;

    private final List<ModulePage> pages;

    private final Map<String, Runnable> actions;

    private DevUiModule(Builder builder) {
        this.id = Names.validate(builder.id, "id");
        Assert.hasText(builder.title, () -> "title of the module '%s' cannot be null or empty".formatted(builder.id));
        String documentation = Texts.orNull(builder.documentation);
        Assert.isTrue(documentation == null || Urls.isHttpUrl(documentation),
                () -> "documentation '%s' of the module '%s' must be an HTTP or HTTPS URL".formatted(documentation, builder.id));
        Assert.notNull(builder.status, "status cannot be null");
        Assert.notNull(builder.items, "items cannot be null");
        Set<String> pageIds = new HashSet<>();
        for (ModulePage page : builder.pages) {
            Assert.isTrue(pageIds.add(page.page().getId()),
                    () -> "pages of the module '%s' cannot contain several pages with the id '%s'".formatted(builder.id, page.page().getId()));
        }
        this.title = builder.title;
        this.description = Texts.orNull(builder.description);
        this.icon = Names.validate(builder.icon, "icon");
        this.order = builder.order;
        this.documentation = documentation;
        this.propertiesPrefix = Texts.orNull(builder.propertiesPrefix);
        this.libraries = List.copyOf(builder.libraries);
        this.status = builder.status;
        this.items = builder.items;
        this.pages = List.copyOf(builder.pages);
        this.actions = Collections.unmodifiableMap(new LinkedHashMap<>(builder.actions));
    }

    /**
     * The identifier of the module, which is unique among the modules
     * and part of the address of its pages.
     */
    public String getId() {
        return id;
    }

    /**
     * The title of the module, which is the name of the technology
     * (e.g. {@code Flyway}).
     */
    public String getTitle() {
        return title;
    }

    /**
     * A one-sentence description of the technology behind the module, if any.
     */
    @Nullable
    public String getDescription() {
        return description;
    }

    /**
     * The name of the icon of the module.
     */
    public String getIcon() {
        return icon;
    }

    /**
     * The position of the card of the module among the others. Lower values come first, and
     * modules with the same order are sorted by title.
     */
    public int getOrder() {
        return order;
    }

    /**
     * The URL of the documentation of the technology, if any.
     */
    @Nullable
    public String getDocumentation() {
        return documentation;
    }

    /**
     * The common prefix of the configuration properties of the technology, if any.
     */
    @Nullable
    public String getPropertiesPrefix() {
        return propertiesPrefix;
    }

    /**
     * The libraries the module builds on. The card shows their versions.
     */
    public List<Library> getLibraries() {
        return libraries;
    }

    /**
     * The supplier of the status of the module. It returns {@code null} when there is no status
     * to show.
     */
    public Supplier<@Nullable Status> getStatus() {
        return status;
    }

    /**
     * The supplier of the items of the card of the module.
     */
    public Supplier<List<CardItem>> getItems() {
        return items;
    }

    /**
     * The pages of the module, in the order the card links to them.
     */
    public List<ModulePage> getPages() {
        return pages;
    }

    /**
     * The actions the developer can run on the module, by name.
     */
    public Map<String, Runnable> getActions() {
        return actions;
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * A library a module builds on, identified by one of its classes. The Dev UI reads the
     * version of the library from the jar the class comes from.
     *
     * @param name the name of the library (e.g. {@code Hibernate})
     * @param type a class of the library
     */
    public record Library(String name, Class<?> type) {

        public Library {
            Assert.hasText(name, "name cannot be null or empty");
            Assert.notNull(type, () -> "type of the library '%s' cannot be null".formatted(name));
        }

    }

    /**
     * A page of a module, with an optional supplier of the count the card shows next to its
     * link, such as the number of rows in its table.
     *
     * @param page the page
     * @param count the supplier of the count shown with the link to the page, if any
     */
    public record ModulePage(DevUiPage page, @Nullable Supplier<Integer> count) {

        public ModulePage {
            Assert.notNull(page, "page cannot be null");
            Assert.isTrue(page.getSection() == null,
                    () -> "page '%s' cannot have a section: a page of a module is not listed in the navigation".formatted(page.getId()));
        }

    }

    /**
     * Builder for {@link DevUiModule}.
     */
    public static final class Builder {

        @Nullable
        private String id;
        @Nullable
        private String title;
        @Nullable
        private String description;
        private String icon = DEFAULT_ICON;
        private int order;
        @Nullable
        private String documentation;
        @Nullable
        private String propertiesPrefix;
        private final List<Library> libraries = new ArrayList<>();
        private Supplier<@Nullable Status> status = () -> null;
        private Supplier<List<CardItem>> items = List::of;
        private final List<ModulePage> pages = new ArrayList<>();
        private final Map<String, Runnable> actions = new LinkedHashMap<>();

        private Builder() {}

        /**
         * The identifier of the module, which must be unique among the modules.
         * It is part of the address of the pages of the module, and can only
         * contain lowercase letters, digits, and single hyphens between them.
         */
        public Builder id(String id) {
            this.id = id;
            return this;
        }

        /**
         * The title of the module, which is the name of the technology
         * (e.g. {@code Flyway}).
         */
        public Builder title(String title) {
            this.title = title;
            return this;
        }

        /**
         * A one-sentence description of the technology behind the module, shown below its
         * title on the card, if any.
         */
        public Builder description(@Nullable String description) {
            this.description = description;
            return this;
        }

        /**
         * The name of the icon of the module, from the
         * <a href="https://lucide.dev/icons">Lucide</a> icon set. It can only contain
         * lowercase letters, digits, and single hyphens between them.
         */
        public Builder icon(String icon) {
            this.icon = icon;
            return this;
        }

        /**
         * The position of the card of the module among the others. Lower values come first.
         * Modules with the same order, 0 by default, are sorted by title.
         */
        public Builder order(int order) {
            this.order = order;
            return this;
        }

        /**
         * The URL of the documentation of the technology, if any. The card links
         * to it from its footer. It must be an HTTP or HTTPS URL.
         */
        public Builder documentation(@Nullable String documentation) {
            this.documentation = documentation;
            return this;
        }

        /**
         * The common prefix of the configuration properties of the technology, such as {@code
         * spring.cache}, if any. The card links from its footer to the configuration properties
         * with that prefix.
         */
        public Builder propertiesPrefix(@Nullable String propertiesPrefix) {
            this.propertiesPrefix = propertiesPrefix;
            return this;
        }

        /**
         * Adds a library the module builds on. The card shows its version. A module can build
         * on several, such as Spring Data JPA and Hibernate.
         *
         * @param name the name of the library (e.g. {@code Hibernate})
         * @param type a class of the library, used to find its version
         */
        public Builder library(String name, Class<?> type) {
            this.libraries.add(new Library(name, type));
            return this;
        }

        /**
         * The supplier of the status of the module, shown next to its title. It is called each
         * time the Modules page is shown, and can return {@code null} when there is no status
         * to show.
         */
        public Builder status(Supplier<@Nullable Status> status) {
            this.status = status;
            return this;
        }

        /**
         * The supplier of the items of the card: facts about the module in this application,
         * links to the tools it comes with, and the actions the developer can run.
         * <p>
         * It is called each time the Modules page is shown, together with the suppliers of the
         * status and of the page counts, on its own thread and at the same time as the
         * suppliers of the other modules. It must be thread-safe. The Dev UI waits a few
         * seconds for a card and shows that it took too long after that, so a supplier should
         * be quick.
         * <p>
         * A supplier is not called as part of a request to the application, so nothing the
         * application binds to its requests is available, such as the security context of a
         * user or a tenant. A supplier that needs one must bind it itself.
         */
        public Builder items(Supplier<List<CardItem>> items) {
            this.items = items;
            return this;
        }

        /**
         * Adds a page of the module. The card links to it, and it is shown under the module,
         * not in the navigation of the Dev UI. The identifier of the page must be unique
         * among the pages of the module, and the page cannot have a section.
         */
        public Builder page(DevUiPage page) {
            this.pages.add(new ModulePage(page, null));
            return this;
        }

        /**
         * Adds a page of the module, with the supplier of the count the card shows next to its
         * link, such as the number of rows in its table. The supplier is called each time the
         * Modules page is shown, so it must be quick.
         */
        public Builder page(DevUiPage page, Supplier<Integer> count) {
            Assert.notNull(count, "count cannot be null");
            this.pages.add(new ModulePage(page, count));
            return this;
        }

        /**
         * Declares an action the developer can run on the module, which an {@link ActionItem}
         * of the card refers to by name. The name can only contain lowercase letters, digits,
         * and single hyphens between them, and a module cannot declare two actions with the
         * same name.
         * <p>
         * An action runs on the thread of the request that triggers it, and several can run at
         * the same time. An exception it throws is reported as a failure of the action.
         */
        public Builder action(String name, Runnable action) {
            Names.validate(name, "action name");
            Assert.notNull(action, () -> "action '%s' cannot be null".formatted(name));
            Assert.isTrue(!this.actions.containsKey(name), () -> "action '%s' is already declared".formatted(name));
            this.actions.put(name, action);
            return this;
        }

        public DevUiModule build() {
            return new DevUiModule(this);
        }

    }

}
