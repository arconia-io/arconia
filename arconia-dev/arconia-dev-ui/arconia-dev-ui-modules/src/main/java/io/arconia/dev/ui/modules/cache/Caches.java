package io.arconia.dev.ui.modules.cache;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.util.ClassUtils;

import io.arconia.dev.ui.api.ActionItem;
import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The caches of the application, across its cache managers, as the Cache module shows and
 * clears them. A cache manager only knows the caches that exist so far. One that creates its
 * caches on first use has none until then.
 */
final class Caches {

    static final String CLEAR_ALL_ACTION = "clear-all";

    private static final String CLEAR_ACTION = "clear";

    /**
     * The separator between the name of a cache manager and the name of a cache in the
     * identifier of a row. A bean name never contains it.
     */
    private static final char SEPARATOR = '/';

    private static final Logger logger = LoggerFactory.getLogger(Caches.class);

    private final Supplier<Map<String, CacheManager>> cacheManagers;

    Caches(Supplier<Map<String, CacheManager>> cacheManagers) {
        this.cacheManagers = cacheManagers;
    }

    TablePage page() {
        return TablePage.builder()
                .id("caches")
                .title("Caches")
                .icon("archive")
                .columns("Cache", "Cache manager", "Entries", "Action")
                .filterColumn("Cache manager")
                .rows(this::rows)
                .action(CLEAR_ACTION, (rowId, value) -> clear(rowId))
                .build();
    }

    /**
     * What the card of the module shows: the kind of each cache manager, which reveals the
     * technology that holds the caches, and a button to clear all the caches when there is at
     * least one. The names of the cache managers are on the Caches page, which shows the cache
     * manager of each cache.
     */
    List<CardItem> items() {
        Map<String, CacheManager> managers = managers();
        List<CardItem> items = new ArrayList<>();
        if (!managers.isEmpty()) {
            items.add(InfoItem.code((managers.size() == 1) ? "Cache manager" : "Cache managers",
                    managers.values().stream().map(manager -> ClassUtils.getShortName(ClassUtils.getUserClass(manager))).toList()));
        }
        if (count() > 0) {
            items.add(ActionItem.builder().label("Clear all caches").action(CLEAR_ALL_ACTION).icon("eraser")
                    .message("All caches were cleared").build());
        }
        return items;
    }

    int count() {
        return managers().values().stream().mapToInt(manager -> manager.getCacheNames().size()).sum();
    }

    void clearAll() {
        managers().values().forEach(manager -> manager.getCacheNames().forEach(name -> {
            Cache cache = manager.getCache(name);
            if (cache != null) {
                cache.clear();
            }
        }));
        logger.info("All the caches were cleared (requested from the Dev UI)");
    }

    /**
     * Clears the cache of a row, which must be one that the page shows. The identifier comes
     * from a request, and some cache managers create a cache for any name they receive.
     */
    private void clear(String rowId) {
        int separator = rowId.indexOf(SEPARATOR);
        String managerName = (separator >= 0) ? rowId.substring(0, separator) : "";
        String cacheName = rowId.substring(separator + 1);
        CacheManager manager = managers().get(managerName);
        Cache cache = (manager != null && manager.getCacheNames().contains(cacheName)) ? manager.getCache(cacheName) : null;
        if (cache == null) {
            throw new IllegalArgumentException("The application no longer has the cache '%s'".formatted(cacheName));
        }
        cache.clear();
        logger.info("The cache '{}' was cleared (requested from the Dev UI)", cache.getName());
    }

    private List<TableRow> rows() {
        List<TableRow> rows = new ArrayList<>();
        managers().forEach((managerName, manager) -> manager.getCacheNames().stream().sorted(String.CASE_INSENSITIVE_ORDER).forEach(name -> {
            Cache cache = manager.getCache(name);
            if (cache == null) {
                return;
            }
            Integer entries = entries(cache.getNativeCache());
            rows.add(TableRow.builder()
                    .id(managerName + SEPARATOR + name)
                    .cells(List.of(TableCell.text(name), TableCell.text(managerName),
                            TableCell.text((entries != null) ? String.valueOf(entries) : ""), TableCell.button(CLEAR_ACTION, "Clear")))
                    .build());
        }));
        return rows;
    }

    /**
     * How many entries a cache holds, when its store can report that without iterating over
     * them.
     */
    private static @Nullable Integer entries(Object store) {
        return (store instanceof Map<?, ?> map) ? map.size() : null;
    }

    /**
     * The cache managers by bean name, sorted by name.
     */
    private Map<String, CacheManager> managers() {
        return new TreeMap<>(this.cacheManagers.get());
    }

}
