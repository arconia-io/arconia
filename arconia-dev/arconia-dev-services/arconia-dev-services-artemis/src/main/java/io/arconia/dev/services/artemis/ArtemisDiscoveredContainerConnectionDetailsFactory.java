package io.arconia.dev.services.artemis;

import org.springframework.boot.artemis.autoconfigure.ArtemisConnectionDetails;
import org.springframework.boot.artemis.autoconfigure.ArtemisMode;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link ArtemisConnectionDetails} for an ActiveMQ Artemis dev service running
 * in a container discovered from another application, to connect to it with the JMS client.
 */
class ArtemisDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<ArtemisConnectionDetails> {

    ArtemisDiscoveredContainerConnectionDetailsFactory() {
        super(ArtemisDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected ArtemisConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new ArtemisDiscoveredConnectionDetails(container);
    }

    private static final class ArtemisDiscoveredConnectionDetails implements ArtemisConnectionDetails {

        private final String brokerUrl;

        private final String user;

        private final String password;

        private ArtemisDiscoveredConnectionDetails(DiscoveredContainer container) {
            ArtemisDevServicesProperties properties = container.getProperties(ArtemisDevServicesProperties.class);
            this.brokerUrl = "tcp://%s:%d".formatted(container.getHost(), container.getMappedPort(ArtemisDevServicesAutoConfiguration.TCP_PORT));
            this.user = properties.getUsername();
            this.password = properties.getPassword();
        }

        @Override
        public ArtemisMode getMode() {
            return ArtemisMode.NATIVE;
        }

        @Override
        public String getBrokerUrl() {
            return brokerUrl;
        }

        @Override
        public String getUser() {
            return user;
        }

        @Override
        public String getPassword() {
            return password;
        }

    }

}
