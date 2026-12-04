package io.arconia.dev.services.core.registration;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.service.connection.ConnectionDetails;
import org.springframework.boot.testcontainers.service.connection.ContainerConnectionDetailsFactory;
import org.springframework.boot.testcontainers.service.connection.ContainerConnectionSource;
import org.testcontainers.containers.Container;

import io.arconia.dev.services.core.registration.DevServiceContainerConnectionDetailsFactory.DevServiceContainerConnectionDetails;

/**
 * Provides connection details for the container of every dev service, whatever it runs.
 * <p>
 * Spring Boot fails to start an application with a service connection that no factory
 * provides connection details for. A dev service runs even when the application has none of
 * the libraries that connect to it, so these connection details make sure there is always
 * one for its container. They carry no information, and the factories for the libraries
 * the application does have provide theirs next to them.
 */
class DevServiceContainerConnectionDetailsFactory
        extends ContainerConnectionDetailsFactory<Container<?>, DevServiceContainerConnectionDetails> {

    @Override
    protected @Nullable DevServiceContainerConnectionDetails getContainerConnectionDetails(ContainerConnectionSource<Container<?>> source) {
        DevServiceContainerConnectionDetails connectionDetails = new DevServiceContainerConnectionDetails(source);
        return connectionDetails.isDevService() ? connectionDetails : null;
    }

    /**
     * {@link ConnectionDetails} stating that a container is the one of a dev service.
     */
    static final class DevServiceContainerConnectionDetails extends ContainerConnectionDetails<Container<?>> {

        private DevServiceContainerConnectionDetails(ContainerConnectionSource<Container<?>> source) {
            super(source);
        }

        private boolean isDevService() {
            return hasAnnotation(DevServiceContainer.class);
        }

    }

}
