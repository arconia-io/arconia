package io.arconia.dev.ui.server.web;

import java.util.Map;
import java.util.TreeMap;

import io.mvnpm.importmap.Aggregator;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import tools.jackson.databind.json.JsonMapper;

/**
 * The import map of the Dev UI, which tells the browser where to load each frontend library from.
 */
final class DevUiImportMap {

    private static final String USAGE_STATISTICS = "@vaadin/vaadin-usage-statistics/";

    private static final String THEME = "@vaadin/aura/";

    private static final JsonMapper jsonMapper = JsonMapper.builder().build();

    private final Map<String, String> imports;

    private DevUiImportMap(Map<String, String> imports) {
        this.imports = imports;
    }

    /**
     * Each library ships its own import map in its jar. The Dev UI merges the import maps
     * found on the class path. The file paths of each library are relative to the path the
     * Dev UI is served at.
     */
    static DevUiImportMap load() {
        return new DevUiImportMap(new TreeMap<>(new Aggregator().aggregate().getImports()));
    }

    /**
     * Returns the location of the files of the library with the given import specifier,
     * relative to the path of the Dev UI, or {@code null} when the library is not on the
     * class path.
     */
    @Nullable
    String path(String specifier) {
        return this.imports.get(specifier);
    }

    /**
     * The import map as JSON, to write into the HTML page of a Dev UI served at the given path.
     */
    String toJson(String basePath) {
        Map<String, String> resolvedImports = new TreeMap<>();
        this.imports.forEach((specifier, path) -> resolvedImports.put(specifier, basePath + path));

        // The Vaadin components collect usage statistics in the browser and send them to Vaadin
        // when they run on a development machine. The Dev UI turns that off, so that using it
        // sends nothing to anyone. Vaadin ships two modules: one that collects, and an opt-out
        // one that does nothing. Opting out means using the second instead of the first. The
        // Dev UI does that here, by resolving the collecting module to the opt-out one.
        String usageStatisticsPath = resolvedImports.get(USAGE_STATISTICS);
        if (usageStatisticsPath != null) {
            resolvedImports.put(USAGE_STATISTICS + "vaadin-usage-statistics.js", usageStatisticsPath + "vaadin-usage-statistics-optout.js");
        }

        // The map is written inside a script element of the page. The browser ends that element
        // at the first closing script tag it finds, even inside a JSON string. No value should
        // contain one, but the paths come from outside, so every "<" is written as its JSON
        // escape, which parses to the same character.
        return jsonMapper.writeValueAsString(Map.of("imports", resolvedImports)).replace("<", "\\u003c");
    }

    /**
     * The path of the theme stylesheet, for a Dev UI served at the given path.
     */
    String themeStylesheet(String basePath) {
        String themePath = this.imports.get(THEME);
        Assert.state(themePath != null, "The theme of the Dev UI is not on the class path");
        return basePath + themePath + "dist/aura.css";
    }

}
