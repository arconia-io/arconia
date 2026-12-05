package io.arconia.dev.ui.modules.data.neo4j;

import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.context.annotation.Bean;
import org.springframework.data.neo4j.core.DatabaseSelectionProvider;
import org.springframework.data.neo4j.core.mapping.Neo4jMappingContext;
import org.springframework.data.neo4j.repository.support.Neo4jRepositoryFactoryBean;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.modules.data.commons.RepositoriesPage;

/**
 * Contributes the Spring Data Neo4j module to the Dev UI.
 */
@AutoConfiguration(afterName = { "org.springframework.boot.data.neo4j.autoconfigure.DataNeo4jAutoConfiguration",
        "org.springframework.boot.data.neo4j.autoconfigure.DataNeo4jRepositoriesAutoConfiguration" })
@ConditionalOnDevMode
@ConditionalOnClass(Neo4jMappingContext.class)
@ConditionalOnSingleCandidate(Neo4jMappingContext.class)
@Incubating
public final class DataNeo4jDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule dataNeo4jDevUiModule(Neo4jMappingContext mappingContext, ListableBeanFactory beanFactory,
            ObjectProvider<DatabaseSelectionProvider> databaseSelectionProviders) {
        RepositoriesPage repositories = new RepositoriesPage(beanFactory, Neo4jRepositoryFactoryBean.class);
        DataNeo4jEntitiesPage entities = new DataNeo4jEntitiesPage(mappingContext, repositories);
        DataNeo4jItems dataNeo4j = new DataNeo4jItems(databaseSelectionProviders);
        return DevUiModule.builder()
                .id("spring-data-neo4j")
                .title("Spring Data Neo4j")
                .description("Spring Data Neo4j maps classes to the nodes and relationships of a Neo4j graph, and provides repositories for them.")
                .icon("library")
                .documentation("https://docs.spring.io/spring-data/neo4j/reference/")
                .propertiesPrefix("spring.data.neo4j")
                .library("Spring Data Neo4j", Neo4jMappingContext.class)
                .items(dataNeo4j::items)
                .page(entities.page(), entities::count)
                .page(repositories.page(), repositories::count)
                .build();
    }

}
