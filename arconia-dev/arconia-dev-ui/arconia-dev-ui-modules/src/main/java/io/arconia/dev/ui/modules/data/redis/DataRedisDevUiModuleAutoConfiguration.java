package io.arconia.dev.ui.modules.data.redis;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.mapping.RedisMappingContext;
import org.springframework.data.redis.repository.support.RedisRepositoryFactoryBean;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.modules.data.commons.RepositoriesPage;

/**
 * Contributes the Spring Data Redis module to the Dev UI.
 */
@AutoConfiguration(afterName = { "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration",
        "org.springframework.boot.data.redis.autoconfigure.DataRedisRepositoriesAutoConfiguration" })
@ConditionalOnDevMode
@ConditionalOnClass({ RedisConnectionFactory.class, DataRedisConnectionDetails.class })
@ConditionalOnBean(RedisConnectionFactory.class)
@Incubating
public final class DataRedisDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule dataRedisDevUiModule(ConfigurableListableBeanFactory beanFactory, ObjectProvider<RedisConnectionFactory> connectionFactories,
            ObjectProvider<RedisMappingContext> mappingContext) {
        DataRedisConnectionItems connection = new DataRedisConnectionItems(beanFactory.getBeanProvider(DataRedisConnectionDetails.class),
                connectionFactories.getIfUnique(), beanFactory.getBeanClassLoader());
        // Spring Boot prepares an application for Redis repositories unless told not to, and
        // the mapping of their entities is the sign of that. The pages are then available even
        // before the application has a repository, as for the other stores. An application that
        // turned the repositories off, to use Redis through a template, as a cache or for its
        // sessions, only gets the card with the server.
        RedisMappingContext entitiesContext = mappingContext.getIfUnique();
        DevUiModule.Builder module = DevUiModule.builder()
                .id("spring-data-redis")
                .title("Spring Data Redis")
                .description("Spring Data Redis provides access to Redis from Spring applications, from low-level connections to templates and repositories.")
                .icon("database-zap")
                .documentation("https://docs.spring.io/spring-data/redis/reference/")
                .propertiesPrefix("spring.data.redis")
                .library("Spring Data Redis", RedisConnectionFactory.class)
                .items(connection::items);
        connection.libraries().forEach(module::library);
        if (entitiesContext != null) {
            RepositoriesPage repositories = new RepositoriesPage(beanFactory, RedisRepositoryFactoryBean.class);
            DataRedisEntitiesPage entities = new DataRedisEntitiesPage(entitiesContext, repositories);
            module.page(entities.page(), entities::count).page(repositories.page(), repositories::count);
        }
        return module.build();
    }

}
