package io.arconia.dev.services.unleash;

import java.net.URI;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;
import io.arconia.openfeature.provider.unleash.autoconfigure.UnleashConnectionDetails;
import io.arconia.testcontainers.unleash.UnleashContainer;

/**
 * Provides the {@link UnleashConnectionDetails} for connecting to an Unleash dev service
 * running in a container discovered from another application. The dev service runs
 * without authentication, so the connection needs no API token.
 */
class UnleashDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<UnleashConnectionDetails> {

    UnleashDiscoveredContainerConnectionDetailsFactory() {
        super(UnleashDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected UnleashConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        URI url = URI.create("http://%s:%d/api".formatted(container.getHost(), container.getMappedPort(UnleashContainer.HTTP_PORT)));
        return () -> url;
    }

}
