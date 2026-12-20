package io.arconia.dev.services.mariadb;

import io.arconia.dev.services.api.config.JdbcDevServicesProperties;
import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.JdbcDiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the JDBC connection details for a MariaDB dev service running in a container
 * discovered from another application.
 */
class MariaDbDiscoveredContainerConnectionDetailsFactory extends JdbcDiscoveredContainerConnectionDetailsFactory {

    MariaDbDiscoveredContainerConnectionDetailsFactory() {
        super(MariaDbDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected String getJdbcUrl(DiscoveredContainer container, JdbcDevServicesProperties properties) {
        return "jdbc:mariadb://%s:%d/%s".formatted(container.getHost(),
                container.getMappedPort(MariaDbDevServicesAutoConfiguration.MARIADB_PORT), properties.getDbName());
    }

}
