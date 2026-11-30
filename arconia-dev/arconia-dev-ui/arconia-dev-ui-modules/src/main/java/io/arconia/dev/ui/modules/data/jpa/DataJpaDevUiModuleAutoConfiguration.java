package io.arconia.dev.ui.modules.data.jpa;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.mapping.JpaMetamodelMappingContext;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactoryBean;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.modules.data.commons.RepositoriesPage;
import io.arconia.dev.ui.modules.jpa.JpaEntitiesPage;

/**
 * Contributes the Spring Data JPA module to the Dev UI.
 */
@AutoConfiguration(afterName = "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration")
@ConditionalOnDevMode
@ConditionalOnClass({ JpaRepositoryFactoryBean.class, JpaMetamodelMappingContext.class })
@ConditionalOnBean(JpaMetamodelMappingContext.class)
@Incubating
public final class DataJpaDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule dataJpaDevUiModule(ConfigurableListableBeanFactory beanFactory) {
        RepositoriesPage repositories = new RepositoriesPage(beanFactory, JpaRepositoryFactoryBean.class);
        // The same entities as in the JPA module, here with the repository of each.
        JpaEntitiesPage entities = new JpaEntitiesPage(beanFactory, repositories::byEntity);
        return DevUiModule.builder()
                .id("spring-data-jpa")
                .title("Spring Data JPA")
                .description("Spring Data JPA provides repositories for JPA, implementing data access from interfaces and deriving queries from method names.")
                .icon("library")
                .documentation("https://docs.spring.io/spring-data/jpa/reference/")
                .propertiesPrefix("spring.data.jpa")
                .library("Spring Data JPA", JpaRepositoryFactoryBean.class)
                .page(entities.page(), entities::count)
                .page(repositories.page(), repositories::count)
                .build();
    }

}
