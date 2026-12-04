package io.arconia.dev.services.core.registration;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.service.connection.ConnectionDetails;
import org.springframework.boot.autoconfigure.service.connection.ConnectionDetailsFactory;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * Base class for {@link ConnectionDetailsFactory} implementations that provide
 * {@link ConnectionDetails} for a dev service running in a {@link DiscoveredContainer}: a
 * container started by another application.
 * <p>
 * A dev service has one factory for each library an application can connect to it with.
 * The connection details are provided for the libraries the application has, the same way
 * Spring Boot provides them for a container the application starts. Implementations are
 * registered in {@code META-INF/spring.factories}, under the {@link ConnectionDetailsFactory} key.
 *
 * @param <D> the type of connection details the factory provides
 */
@Incubating
public abstract class DiscoveredContainerConnectionDetailsFactory<D extends ConnectionDetails>
        implements ConnectionDetailsFactory<DiscoveredContainer, D> {

    private final String serviceName;

    /**
     * Create a factory for the dev service with the given name.
     */
    protected DiscoveredContainerConnectionDetailsFactory(String serviceName) {
        Assert.hasText(serviceName, "serviceName cannot be null or empty");
        this.serviceName = serviceName;
    }

    @Override
    public final @Nullable D getConnectionDetails(DiscoveredContainer container) {
        if (!serviceName.equals(container.serviceName())) {
            return null;
        }
        return getDiscoveredContainerConnectionDetails(container);
    }

    /**
     * Get the connection details for the given container, which runs the dev service of this
     * factory. May return {@code null} if no connection details can be provided.
     */
    protected abstract @Nullable D getDiscoveredContainerConnectionDetails(DiscoveredContainer container);

}
