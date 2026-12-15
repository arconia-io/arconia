package io.arconia.openfeature.provider.unleash.testcontainers;

import java.net.URI;

import org.springframework.boot.testcontainers.service.connection.ContainerConnectionDetailsFactory;
import org.springframework.boot.testcontainers.service.connection.ContainerConnectionSource;

import io.arconia.openfeature.provider.unleash.autoconfigure.UnleashConnectionDetails;
import io.arconia.openfeature.provider.unleash.autoconfigure.UnleashFeatureProviderAutoConfiguration;
import io.arconia.testcontainers.unleash.UnleashContainer;

/**
 * Factory for creating {@link UnleashConnectionDetails} for an Unleash container.
 * The container runs without authentication, so the connection needs no API token.
 */
class UnleashContainerConnectionDetailsFactory extends ContainerConnectionDetailsFactory<UnleashContainer, UnleashConnectionDetails> {

    UnleashContainerConnectionDetailsFactory() {
        super(ANY_CONNECTION_NAME, UnleashFeatureProviderAutoConfiguration.class.getName());
    }

    @Override
    protected UnleashConnectionDetails getContainerConnectionDetails(ContainerConnectionSource<UnleashContainer> source) {
        return new UnleashContainerConnectionDetails(source);
    }

    private static final class UnleashContainerConnectionDetails extends ContainerConnectionDetails<UnleashContainer> implements UnleashConnectionDetails {

        private UnleashContainerConnectionDetails(ContainerConnectionSource<UnleashContainer> source) {
            super(source);
        }

        @Override
        public URI getUrl() {
            return URI.create(getContainer().getApiUrl());
        }

    }

}
