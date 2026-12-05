package io.arconia.dev.ui.modules.neo4j;

import org.neo4j.driver.Driver;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.neo4j.autoconfigure.Neo4jConnectionDetails;
import org.springframework.context.annotation.Bean;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Contributes the Neo4j module to the Dev UI.
 */
@AutoConfiguration(afterName = "org.springframework.boot.neo4j.autoconfigure.Neo4jAutoConfiguration")
@ConditionalOnDevMode
@ConditionalOnClass({ Driver.class, Neo4jConnectionDetails.class })
@ConditionalOnBean(Driver.class)
@Incubating
public final class Neo4jDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule neo4jDevUiModule(ObjectProvider<Neo4jConnectionDetails> connectionDetails, ObjectProvider<Driver> drivers) {
        Neo4jItems items = new Neo4jItems(connectionDetails, drivers);
        return DevUiModule.builder()
                .id("neo4j")
                .title("Neo4j")
                .description("Spring Boot configures the Neo4j Java Driver to connect to a Neo4j graph database.")
                .icon("waypoints")
                .documentation("https://docs.spring.io/spring-boot/reference/data/nosql.html#data.nosql.neo4j")
                .propertiesPrefix("spring.neo4j")
                .library("Neo4j Java Driver", Driver.class)
                .items(items::items)
                .build();
    }

}
