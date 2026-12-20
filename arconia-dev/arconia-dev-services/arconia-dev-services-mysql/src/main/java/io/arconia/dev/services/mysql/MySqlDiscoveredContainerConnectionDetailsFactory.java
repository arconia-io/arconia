package io.arconia.dev.services.mysql;

import org.testcontainers.mysql.MySQLContainer;

import io.arconia.dev.services.api.config.JdbcDevServicesProperties;
import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.JdbcDiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the JDBC connection details for a MySQL dev service running in a container
 * discovered from another application.
 */
class MySqlDiscoveredContainerConnectionDetailsFactory extends JdbcDiscoveredContainerConnectionDetailsFactory {

    MySqlDiscoveredContainerConnectionDetailsFactory() {
        super(MySqlDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected String getJdbcUrl(DiscoveredContainer container, JdbcDevServicesProperties properties) {
        return "jdbc:mysql://%s:%d/%s".formatted(container.getHost(),
                container.getMappedPort(MySQLContainer.MYSQL_PORT), properties.getDbName());
    }

}
