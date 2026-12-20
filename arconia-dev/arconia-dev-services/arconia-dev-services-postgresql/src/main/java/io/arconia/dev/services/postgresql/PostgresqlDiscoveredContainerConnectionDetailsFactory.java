package io.arconia.dev.services.postgresql;

import org.testcontainers.postgresql.PostgreSQLContainer;

import io.arconia.dev.services.api.config.JdbcDevServicesProperties;
import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.JdbcDiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the JDBC connection details for a PostgreSQL dev service running in a container
 * discovered from another application.
 */
class PostgresqlDiscoveredContainerConnectionDetailsFactory extends JdbcDiscoveredContainerConnectionDetailsFactory {

    PostgresqlDiscoveredContainerConnectionDetailsFactory() {
        super(PostgresqlDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected String getJdbcUrl(DiscoveredContainer container, JdbcDevServicesProperties properties) {
        return "jdbc:postgresql://%s:%d/%s?loggerLevel=OFF".formatted(container.getHost(),
                container.getMappedPort(PostgreSQLContainer.POSTGRESQL_PORT), properties.getDbName());
    }

}
