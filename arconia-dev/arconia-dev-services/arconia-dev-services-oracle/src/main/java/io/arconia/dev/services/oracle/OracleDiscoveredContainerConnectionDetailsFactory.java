package io.arconia.dev.services.oracle;

import io.arconia.dev.services.api.config.JdbcDevServicesProperties;
import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.JdbcDiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the JDBC connection details for an Oracle dev service running in a container
 * discovered from another application.
 */
class OracleDiscoveredContainerConnectionDetailsFactory extends JdbcDiscoveredContainerConnectionDetailsFactory {

    OracleDiscoveredContainerConnectionDetailsFactory() {
        super(OracleDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected String getJdbcUrl(DiscoveredContainer container, JdbcDevServicesProperties properties) {
        return "jdbc:oracle:thin:@%s:%d/%s".formatted(container.getHost(),
                container.getMappedPort(OracleDevServicesAutoConfiguration.ORACLE_PORT), properties.getDbName());
    }

}
