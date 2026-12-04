package io.arconia.dev.services.oracle.xe;

import io.arconia.dev.services.api.config.JdbcDevServicesProperties;
import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.JdbcDiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the JDBC connection details for an Oracle XE dev service running in a container
 * discovered from another application.
 */
class OracleXeDiscoveredContainerConnectionDetailsFactory extends JdbcDiscoveredContainerConnectionDetailsFactory {

    OracleXeDiscoveredContainerConnectionDetailsFactory() {
        super(OracleXeDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected String getJdbcUrl(DiscoveredContainer container, JdbcDevServicesProperties properties) {
        return "jdbc:oracle:thin:@%s:%d/%s".formatted(container.host(),
                container.mappedPort(OracleXeDevServicesAutoConfiguration.ORACLE_PORT), properties.getDbName());
    }

}
