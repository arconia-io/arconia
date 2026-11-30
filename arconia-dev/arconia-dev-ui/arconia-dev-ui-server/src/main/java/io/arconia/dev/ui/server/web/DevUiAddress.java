package io.arconia.dev.ui.server.web;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * The target of a Dev UI API path: the navigation, the application log, a page, the log of a
 * page, or an action, either of the Dev UI itself or of a module.
 * <p>
 * This is the only place where the paths are parsed:
 * <ul>
 * <li>{@code /api/pages} for the navigation;</li>
 * <li>{@code /api/logs} for the application log;</li>
 * <li>{@code /api/actions/{action}} for an action of the Dev UI itself;</li>
 * <li>{@code /api/pages/{page}} and {@code /api/modules/{module}/pages/{page}} for a page;</li>
 * <li>the same followed by {@code /logs} for the log of one of its cards;</li>
 * <li>the same followed by {@code /actions/{action}} for an action of the page;</li>
 * <li>{@code /api/modules/{module}/actions/{action}} for an action of a module.</li>
 * </ul>
 * A page can have any identifier, including {@code logs} and {@code actions}. The meaning of
 * a path depends on the position of each segment, not on its last segment.
 */
sealed interface DevUiAddress {

    String MODULES = "modules";

    String PAGES = "pages";

    String LOGS = "logs";

    String ACTIONS = "actions";

    /**
     * The navigation: the list of pages.
     */
    record Navigation() implements DevUiAddress {}

    /**
     * The application log.
     */
    record ApplicationLog() implements DevUiAddress {}

    /**
     * An action of the Dev UI itself, such as restarting the application. The name is the
     * whole rest of the path, so that an unknown name gets a "not found" response.
     */
    record ApplicationAction(String action) implements DevUiAddress {}

    /**
     * A page of the module with the given identifier, or of the Dev UI itself.
     */
    record Page(@Nullable String module, String page) implements DevUiAddress {}

    /**
     * The log of a card of a page.
     */
    record Log(@Nullable String module, String page) implements DevUiAddress {}

    /**
     * An action of a page. The name is empty when the path ends right before it.
     */
    record PageAction(@Nullable String module, String page, String action) implements DevUiAddress {}

    /**
     * An action of a module. The name is empty when the path ends right before it.
     */
    record ModuleAction(String module, String action) implements DevUiAddress {}

    /**
     * Parses the given path, relative to the path of the Dev UI. Returns {@code null} when
     * the path matches none of the targets.
     */
    static @Nullable DevUiAddress of(String path) {
        if (!path.startsWith(DevUiApi.PATH)) {
            return null;
        }
        String rest = path.substring(DevUiApi.PATH.length());
        if (rest.equals(PAGES)) {
            return new Navigation();
        }
        if (rest.equals(LOGS)) {
            return new ApplicationLog();
        }
        if (rest.startsWith(ACTIONS + "/")) {
            return new ApplicationAction(rest.substring(ACTIONS.length() + 1));
        }
        List<String> parts = List.of(rest.split("/", -1));
        String module = null;
        if (parts.size() >= 2 && parts.get(0).equals(MODULES)) {
            module = parts.get(1);
            parts = parts.subList(2, parts.size());
            if (module.isEmpty()) {
                return null;
            }
            if (parts.size() == 2 && parts.get(0).equals(ACTIONS)) {
                return new ModuleAction(module, parts.get(1));
            }
        }
        if (parts.size() < 2 || !parts.get(0).equals(PAGES) || parts.get(1).isEmpty()) {
            return null;
        }
        String page = parts.get(1);
        if (parts.size() == 2) {
            return new Page(module, page);
        }
        if (parts.size() == 3 && parts.get(2).equals(LOGS)) {
            return new Log(module, page);
        }
        if (parts.size() == 4 && parts.get(2).equals(ACTIONS)) {
            return new PageAction(module, page, parts.get(3));
        }
        return null;
    }

}
