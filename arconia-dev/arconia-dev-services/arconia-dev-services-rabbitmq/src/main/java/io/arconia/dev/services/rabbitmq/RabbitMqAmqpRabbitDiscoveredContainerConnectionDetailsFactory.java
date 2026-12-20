package io.arconia.dev.services.rabbitmq;

import org.springframework.boot.amqp.rabbitmq.autoconfigure.AmqpRabbitConnectionDetails;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link AmqpRabbitConnectionDetails} for a RabbitMQ dev service running in a
 * container discovered from another application, to connect to it over AMQP 1.0 with the
 * RabbitMQ client.
 */
class RabbitMqAmqpRabbitDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<AmqpRabbitConnectionDetails> {

    RabbitMqAmqpRabbitDiscoveredContainerConnectionDetailsFactory() {
        super(RabbitMqDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected AmqpRabbitConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new RabbitMqAmqpRabbitDiscoveredConnectionDetails(container);
    }

    private static final class RabbitMqAmqpRabbitDiscoveredConnectionDetails implements AmqpRabbitConnectionDetails {

        private final Address address;

        private final String username;

        private final String password;

        private RabbitMqAmqpRabbitDiscoveredConnectionDetails(DiscoveredContainer container) {
            RabbitMqDevServicesProperties properties = container.getProperties(RabbitMqDevServicesProperties.class);
            this.address = new Address(container.getHost(), container.getMappedPort(RabbitMqDevServicesAutoConfiguration.AMQP_PORT));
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
