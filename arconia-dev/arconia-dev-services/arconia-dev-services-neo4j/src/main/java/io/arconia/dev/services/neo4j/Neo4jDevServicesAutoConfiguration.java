package io.arconia.dev.services.neo4j;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.neo4j.Neo4jDevServicesAutoConfiguration.Neo4jDevServicesRegistrar;

/**
 * Auto-configuration for Neo4j Dev Services.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("neo4j")
@EnableConfigurationProperties(Neo4jDevServicesProperties.class)
@Import(Neo4jDevServicesRegistrar.class)
public final class Neo4jDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "neo4j";

    static ArconiaNeo4jContainer createContainer(Neo4jDevServicesProperties properties) {
        return new ArconiaNeo4jContainer(properties);
    }

    static class Neo4jDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(Neo4jDevServicesProperties.CONFIG_PREFIX, Neo4jDevServicesProperties.class);

            registry.registerDevService(service -> service
                    .name(SERVICE_NAME)
                    .title("Neo4j")
                    .description("Graph database for connected data, queried with Cypher and searchable with vector indexes.")
                    .icon("waypoints")
                    .properties(properties)
                    .container(ArconiaNeo4jContainer.class, () -> createContainer(properties))
                    .port(ArconiaNeo4jContainer.BOLT_PORT)
                    .additionalPort(ArconiaNeo4jContainer.HTTP_PORT, properties.getBrowserPort())
                    .link("Neo4j Browser", ArconiaNeo4jContainer.HTTP_PORT, "/browser/"));
        }

    }

}
