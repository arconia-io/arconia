package io.arconia.dev.ui.modules.cache;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.DevUiModule;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link CacheDevUiModuleAutoConfiguration}.
 */
class CacheDevUiModuleAutoConfigurationTests {

    private static final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CacheDevUiModuleAutoConfiguration.class));

    @Test
    void moduleIsContributedInDevModeWhenTheApplicationHasACacheManager() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withBean("cacheManager", CacheManager.class, () -> new ConcurrentMapCacheManager("products"))
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("cache");
                    assertThat(module.getTitle()).isEqualTo("Cache");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("spring.cache");
                    assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("caches");
                    assertThat(module.getPages().getFirst().count().get()).isEqualTo(1);
                    assertThat(module.getItems().get()).extracting(CardItem::getLabel).containsExactly("Cache manager", "Clear all caches");
                    assertThat(module.getActions()).containsOnlyKeys("clear-all");

                    context.getBean(CacheManager.class).getCache("products").put(1, "Chair");
                    module.getActions().get("clear-all").run();

                    assertThat(context.getBean(CacheManager.class).getCache("products").get(1)).isNull();
                });
    }

    /**
     * The properties under {@code spring.cache} belong to the cache support of Spring Boot.
     * An application that declares its own cache manager may not have that support, and the
     * card then has no properties to link to.
     */
    @Test
    void cardHasNoPropertiesToLinkToWithoutTheCacheSupportOfSpringBoot() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader("org.springframework.boot.cache"))
                .withBean("cacheManager", CacheManager.class, () -> new ConcurrentMapCacheManager("products"))
                .run(context -> assertThat(context.getBean(DevUiModule.class).getPropertiesPrefix()).isNull());
    }

    @Test
    void moduleIsNotContributedWithoutACacheManager() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .withBean("cacheManager", CacheManager.class, () -> new ConcurrentMapCacheManager("products"))
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

}
