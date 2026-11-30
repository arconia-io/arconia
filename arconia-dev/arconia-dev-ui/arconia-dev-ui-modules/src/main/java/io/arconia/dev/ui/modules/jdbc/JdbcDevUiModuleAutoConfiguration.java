package io.arconia.dev.ui.modules.jdbc;

import javax.sql.DataSource;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;
import org.springframework.context.annotation.Bean;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Contributes the JDBC module to the Dev UI.
 */
@AutoConfiguration(afterName = "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration")
@ConditionalOnDevMode
@ConditionalOnClass({ DataSource.class, JdbcConnectionDetails.class })
@ConditionalOnBean(DataSource.class)
@Incubating
public final class JdbcDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule jdbcDevUiModule(ConfigurableListableBeanFactory beanFactory) {
        DataSourceItems dataSources = new DataSourceItems(beanFactory);
        DevUiModule.Builder module = DevUiModule.builder()
                .id("jdbc")
                .title("JDBC")
                .description("Spring Boot configures a pooled DataSource for a SQL database, and the Spring Framework JDBC support to work with it.")
                .icon("database")
                .documentation("https://docs.spring.io/spring-boot/reference/data/sql.html")
                .propertiesPrefix("spring.datasource")
                .items(dataSources::items);
        dataSources.libraries().forEach(module::library);
        return module.build();
    }

}
