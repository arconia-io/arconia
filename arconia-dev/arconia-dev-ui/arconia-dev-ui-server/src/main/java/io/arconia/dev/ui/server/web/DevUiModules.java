package io.arconia.dev.ui.server.web;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.DevUiModule.ModulePage;
import io.arconia.dev.ui.api.DevUiPage;

/**
 * The modules of the Dev UI, in the order their cards are shown. A module is a technology
 * the application uses, contributed by the library that knows about it.
 */
final class DevUiModules {

    /**
     * The identifier of the Modules page, which the Dev UI provides itself.
     */
    static final String PAGE_ID = "modules";

    static final String PAGE_TITLE = "Modules";

    static final String PAGE_ICON = "blocks";

    private static final String FALLBACK_ICON = "package";

    private static final Logger logger = LoggerFactory.getLogger(DevUiModules.class);

    private static final Comparator<DevUiModule> CARD_ORDER = Comparator.comparingInt(DevUiModule::getOrder)
            .thenComparing(DevUiModule::getTitle, String.CASE_INSENSITIVE_ORDER);

    private final Map<String, DevUiModule> modules = new LinkedHashMap<>();

    private final Map<String, String> icons = new HashMap<>();

    private final Map<Class<?>, String> versions = new HashMap<>();

    private final DevUiIcons iconSet;

    /**
     * When two modules have the same identifier, the first one in card order is kept and the
     * other is left out with a warning. A module or a module page whose icon doesn't exist in
     * the icon set gets a generic icon, also with a warning. Neither problem must prevent the
     * application from starting. The versions of the libraries are read once, because they
     * don't change while the application runs.
     */
    DevUiModules(Collection<DevUiModule> modules, DevUiIcons icons) {
        this.iconSet = icons;
        modules.stream().sorted(CARD_ORDER).forEach(module -> {
            DevUiModule existingModule = this.modules.putIfAbsent(module.getId(), module);
            if (existingModule != null) {
                logger.warn("The Dev UI module '{}' is left out because the module '{}' has the same identifier '{}'",
                        module.getTitle(), existingModule.getTitle(), module.getId());
                return;
            }
            if (icons.has(module.getIcon())) {
                this.icons.put(module.getId(), module.getIcon());
            } else {
                logger.warn("The Dev UI module '{}' is shown with a generic icon because there is no icon named '{}'",
                        module.getTitle(), module.getIcon());
                this.icons.put(module.getId(), FALLBACK_ICON);
            }
            for (ModulePage modulePage : module.getPages()) {
                DevUiPage page = modulePage.page();
                if (!icons.has(page.getIcon())) {
                    logger.warn("The page '{}' of the Dev UI module '{}' is shown with a generic icon because there is no icon named '{}'",
                            page.getTitle(), module.getTitle(), page.getIcon());
                }
            }
            for (Library library : module.getLibraries()) {
                String version = LibraryVersion.of(library.type());
                if (version != null) {
                    this.versions.put(library.type(), version);
                }
            }
        });
    }

    boolean isEmpty() {
        return this.modules.isEmpty();
    }

    List<DevUiModule> all() {
        return List.copyOf(this.modules.values());
    }

    @Nullable
    DevUiModule find(String id) {
        return this.modules.get(id);
    }

    static @Nullable DevUiPage findPage(DevUiModule module, String pageId) {
        return module.getPages().stream()
                .map(ModulePage::page)
                .filter(page -> page.getId().equals(pageId))
                .findFirst()
                .orElse(null);
    }

    String icon(DevUiModule module) {
        return this.icons.getOrDefault(module.getId(), FALLBACK_ICON);
    }

    String icon(DevUiPage page) {
        return this.iconSet.has(page.getIcon()) ? page.getIcon() : DevUiIcons.FALLBACK;
    }

    @Nullable
    String version(Library library) {
        return this.versions.get(library.type());
    }

}
