package io.arconia.dev.services.keycloak;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link KeycloakConnectionDetails} for connecting to a Keycloak dev service running
 * in a container discovered from another application.
 */
class KeycloakDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<KeycloakConnectionDetails> {

    KeycloakDiscoveredContainerConnectionDetailsFactory() {
        super(KeycloakDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected KeycloakConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new KeycloakDiscoveredConnectionDetails(container);
    }

    private static final class KeycloakDiscoveredConnectionDetails implements KeycloakConnectionDetails {

        private final String authServerUrl;

        private final String realm;

        private KeycloakDiscoveredConnectionDetails(DiscoveredContainer container) {
            KeycloakDevServicesProperties properties = container.getProperties(KeycloakDevServicesProperties.class);
            this.authServerUrl = "http://%s:%d".formatted(container.getHost(),
                    container.getMappedPort(ArconiaKeycloakContainer.HTTP_PORT));
            this.realm = KeycloakRealmMetadata.resolveRealmName(properties);
        }

        @Override
        public String getAuthServerUrl() {
            return authServerUrl;
        }

        @Override
        public String getRealm() {
            return realm;
        }

    }

}
