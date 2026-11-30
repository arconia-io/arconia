package io.arconia.dev.ui.modules.data.jdbc;

import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jdbc.core.mapping.JdbcMappingContext;
import org.springframework.data.jdbc.repository.support.JdbcRepositoryFactoryBean;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.modules.data.commons.RepositoriesPage;

/**
 * Contributes the Spring Data JDBC module to the Dev UI.
 */
@AutoConfiguration(afterName = "org.springframework.boot.data.jdbc.autoconfigure.DataJdbcRepositoriesAutoConfiguration")
@ConditionalOnDevMode
@ConditionalOnClass(JdbcMappingContext.class)
@ConditionalOnSingleCandidate(JdbcMappingContext.class)
@Incubating
public final class DataJdbcDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule dataJdbcDevUiModule(JdbcMappingContext mappingContext, ListableBeanFactory beanFactory) {
        RepositoriesPage repositories = new RepositoriesPage(beanFactory, JdbcRepositoryFactoryBean.class);
        DataJdbcEntitiesPage entities = new DataJdbcEntitiesPage(mappingContext, repositories);
        DataJdbcItems dataJdbc = new DataJdbcItems(beanFactory);
        return DevUiModule.builder()
                .id("spring-data-jdbc")
                .title("Spring Data JDBC")
                .description("Spring Data JDBC provides repositories for SQL databases, following domain-driven design with aggregates as the unit of persistence.")
                .icon("library")
                .documentation("https://docs.spring.io/spring-data/relational/reference/jdbc.html")
                .propertiesPrefix("spring.data.jdbc")
                .library("Spring Data JDBC", JdbcMappingContext.class)
                .items(dataJdbc::items)
                .page(entities.page(), entities::count)
                .page(repositories.page(), repositories::count)
                .build();
    }

}
