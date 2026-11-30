package io.arconia.dev.ui.modules.cache;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.support.NoOpCacheManager;

import io.arconia.dev.ui.api.ActionItem;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link Caches}.
 */
@ExtendWith(OutputCaptureExtension.class)
class CachesTests {

    private final ConcurrentMapCacheManager shopCaches = new ConcurrentMapCacheManager();

    private final ConcurrentMapCacheManager adminCaches = new ConcurrentMapCacheManager();

    private final Map<String, CacheManager> managers = new LinkedHashMap<>(Map.of("shopCaches", this.shopCaches, "adminCaches", this.adminCaches));

    private final Caches caches = new Caches(() -> this.managers);

    private final TablePage page = this.caches.page();

    @BeforeEach
    void fillCaches() {
        this.shopCaches.getCache("products").put(1, "Chair");
        this.shopCaches.getCache("products").put(2, "Table");
        this.shopCaches.getCache("orders").put(42, "Two chairs");
        this.adminCaches.getCache("users/roles").put("ada", "admin");
    }

    @Nested
    class Page {

        @Test
        void pageListsTheCachesOfEveryCacheManager() {
            assertThat(page.getId()).isEqualTo("caches");
            assertThat(page.getColumns()).containsExactly("Cache", "Cache manager", "Entries", "Action");
            assertThat(page.getFilterColumn()).isEqualTo("Cache manager");
            assertThat(page.getActions()).containsOnlyKeys("clear");
            assertThat(page.getRows().get()).extracting(TableRow::getId)
                    .containsExactly("adminCaches/users/roles", "shopCaches/orders", "shopCaches/products");
            assertThat(caches.count()).isEqualTo(3);
        }

        @Test
        void rowTellsWhatACacheHoldsAndLetsClearIt() {
            assertThat(row("shopCaches/products").getCells()).containsExactly(TableCell.text("products"), TableCell.text("shopCaches"),
                    TableCell.text("2"), TableCell.button("clear", "Clear"));
        }

        @Test
        void cacheManagerWithoutCachesHasNoRows() {
            managers.clear();
            managers.put("none", new NoOpCacheManager());

            assertThat(page.getRows().get()).isEmpty();
            assertThat(caches.count()).isZero();
        }

    }

    @Nested
    class Card {

        @Test
        void cardTellsTheCacheManagersAndOffersToClearTheCaches() {
            assertThat(caches.items()).containsExactly(
                    // The kind of each cache manager. Their names are on the Caches page.
                    InfoItem.builder().label("Cache managers").values(List.of("ConcurrentMapCacheManager", "ConcurrentMapCacheManager"))
                            .code(true).build(),
                    ActionItem.builder().label("Clear all caches").action("clear-all").icon("eraser").message("All caches were cleared").build());
        }

        @Test
        void cardWithoutCachesHasNothingToClear() {
            managers.clear();
            managers.put("none", new NoOpCacheManager());

            assertThat(caches.items()).containsExactly(
                    InfoItem.builder().label("Cache manager").value("NoOpCacheManager").code(true).build());
        }

    }

    @Nested
    class Clearing {

        @Test
        void oneCacheIsCleared(CapturedOutput output) {
            page.getActions().get("clear").perform("shopCaches/products", "");

            assertThat(shopCaches.getCache("products").get(1)).isNull();
            assertThat(shopCaches.getCache("orders").get(42)).isNotNull();
            assertThat(output).contains("The cache 'products' was cleared (requested from the Dev UI)");
        }

        @Test
        void cacheWithASlashInItsNameIsCleared() {
            page.getActions().get("clear").perform("adminCaches/users/roles", "");

            assertThat(adminCaches.getCache("users/roles").get("ada")).isNull();
        }

        @Test
        void allCachesAreCleared(CapturedOutput output) {
            caches.clearAll();

            assertThat(shopCaches.getCache("products").get(1)).isNull();
            assertThat(shopCaches.getCache("orders").get(42)).isNull();
            assertThat(adminCaches.getCache("users/roles").get("ada")).isNull();
            assertThat(output).contains("All the caches were cleared (requested from the Dev UI)");
        }

        @Test
        void whenTheCacheDoesNotExistThenItIsNotCreated(CapturedOutput output) {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> page.getActions().get("clear").perform("shopCaches/unknown", ""))
                    .withMessage("The application no longer has the cache 'unknown'");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> page.getActions().get("clear").perform("unknown/products", ""))
                    .withMessage("The application no longer has the cache 'products'");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> page.getActions().get("clear").perform("products", ""))
                    .withMessage("The application no longer has the cache 'products'");
            assertThat(shopCaches.getCacheNames()).doesNotContain("unknown");
            assertThat(output).doesNotContain("unknown");
        }

    }

    private TableRow row(String id) {
        return this.page.getRows().get().stream().filter(row -> row.getId().equals(id)).findFirst().orElseThrow();
    }

}
