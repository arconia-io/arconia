package io.arconia.dev.services.mysql;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServiceCategories;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.mysql.MySqlDevServicesAutoConfiguration.MySqlDevServicesRegistrar;

/**
 * Auto-configuration for MySQL Dev Services.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("mysql")
@EnableConfigurationProperties(MySqlDevServicesProperties.class)
@Import(MySqlDevServicesRegistrar.class)
public final class MySqlDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "mysql";

    static final String COMPATIBLE_IMAGE_NAME = "mysql";

    static MySQLContainer createContainer(MySqlDevServicesProperties properties) {
        return new ArconiaMySqlContainer(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME));
    }

    static class MySqlDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(MySqlDevServicesProperties.CONFIG_PREFIX, MySqlDevServicesProperties.class);

            registry.registerDevService(service -> service
                    .name(SERVICE_NAME)
                    .title("MySQL")
                    .description("Open-source relational database for transactional applications.")
                    .icon("database")
                    .category(DevServiceCategories.JDBC)
                    .properties(properties)
                    .container(MySQLContainer.class, () -> createContainer(properties))
                    .port(MySQLContainer.MYSQL_PORT));
        }

    }

}
