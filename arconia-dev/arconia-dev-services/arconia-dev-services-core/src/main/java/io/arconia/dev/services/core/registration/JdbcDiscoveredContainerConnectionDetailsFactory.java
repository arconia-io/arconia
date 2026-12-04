package io.arconia.dev.services.core.registration;

import org.springframework.boot.jdbc.autoconfigure.JdbcConnectionDetails;

import io.arconia.core.annotations.Incubating;
import io.arconia.dev.services.api.config.JdbcDevServicesProperties;

/**
 * Base class for the factories that provide {@link JdbcConnectionDetails} for a relational
 * database dev service running in a {@link DiscoveredContainer}. The credentials come from
 * the {@link JdbcDevServicesProperties} of the dev service, and an implementation only says
 * how the JDBC URL of its database is built.
 */
@Incubating
public abstract class JdbcDiscoveredContainerConnectionDetailsFactory
        extends DiscoveredContainerConnectionDetailsFactory<JdbcConnectionDetails> {

    /**
     * Create a factory for the dev service with the given name.
     */
    protected JdbcDiscoveredContainerConnectionDetailsFactory(String serviceName) {
        super(serviceName);
    }

    @Override
    protected final JdbcConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        JdbcDevServicesProperties properties = container.properties(JdbcDevServicesProperties.class);
        return new JdbcDiscoveredConnectionDetails(getJdbcUrl(container, properties), properties.getUsername(), properties.getPassword());
    }

    /**
     * The JDBC URL to connect to the database running in the given container, in the same
     * format the container of the dev service reports it.
     */
    protected abstract String getJdbcUrl(DiscoveredContainer container, JdbcDevServicesProperties properties);

}
