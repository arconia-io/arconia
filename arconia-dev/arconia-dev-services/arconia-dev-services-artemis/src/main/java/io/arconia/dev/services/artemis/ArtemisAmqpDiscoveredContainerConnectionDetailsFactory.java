package io.arconia.dev.services.artemis;

import org.springframework.boot.amqp.autoconfigure.AmqpConnectionDetails;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link AmqpConnectionDetails} for an ActiveMQ Artemis dev service running in
 * a container discovered from another application, to connect to it over AMQP 1.0.
 */
class ArtemisAmqpDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<AmqpConnectionDetails> {

    ArtemisAmqpDiscoveredContainerConnectionDetailsFactory() {
        super(ArtemisDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected AmqpConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new ArtemisAmqpDiscoveredConnectionDetails(container);
    }

    private static final class ArtemisAmqpDiscoveredConnectionDetails implements AmqpConnectionDetails {

        private final Address address;

        private final String username;

        private final String password;

        private ArtemisAmqpDiscoveredConnectionDetails(DiscoveredContainer container) {
            ArtemisDevServicesProperties properties = container.getProperties(ArtemisDevServicesProperties.class);
            this.address = new Address(container.getHost(), container.getMappedPort(ArtemisDevServicesAutoConfiguration.AMQP_PORT));
            this.username = properties.getUsername();
            this.password = properties.getPassword();
        }

        @Override
        public Address getAddress() {
            return address;
        }

        @Override
        public String getUsername() {
            return username;
        }

        @Override
        public String getPassword() {
            return password;
        }

    }

}
