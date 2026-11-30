package io.arconia.dev.ui.modules.cache;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.util.ClassUtils;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Contributes the Cache module to the Dev UI.
 */
@AutoConfiguration(afterName = CacheDevUiModuleAutoConfiguration.SPRING_BOOT_CACHE)
@ConditionalOnDevMode
@ConditionalOnBean(CacheManager.class)
@Incubating
public final class CacheDevUiModuleAutoConfiguration {

    static final String SPRING_BOOT_CACHE = "org.springframework.boot.cache.autoconfigure.CacheAutoConfiguration";

    @Bean
    DevUiModule cacheDevUiModule(ConfigurableListableBeanFactory beanFactory) {
        Caches caches = new Caches(() -> beanFactory.getBeansOfType(CacheManager.class, false, false));
        // The properties belong to the cache support of Spring Boot. An application that
        // declares its own cache manager may not have it, and then there is nothing to link to.
        boolean springBootCache = ClassUtils.isPresent(SPRING_BOOT_CACHE, beanFactory.getBeanClassLoader());
        return DevUiModule.builder()
                .id("cache")
                .title("Cache")
                .description("The Spring Framework cache abstraction adds caching to methods transparently, with the same code working across caching providers.")
                .icon("zap")
                .documentation("https://docs.spring.io/spring-boot/reference/io/caching.html")
                .propertiesPrefix(springBootCache ? "spring.cache" : null)
                .library("Spring Framework", CacheManager.class)
                .items(caches::items)
                .action(Caches.CLEAR_ALL_ACTION, caches::clearAll)
                .page(caches.page(), caches::count)
                .build();
    }

}
