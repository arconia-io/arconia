package io.arconia.dev.services.rabbitmq;

import org.springframework.boot.amqp.autoconfigure.AmqpConnectionDetails;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link AmqpConnectionDetails} for a RabbitMQ dev service running in a
 * container discovered from another application, to connect to it over AMQP 1.0 with a
 * generic client.
 * <p>
 * These connection details have no SSL support in Spring Boot, so they always use the plain
 * AMQP port, which RabbitMQ keeps serving when the dev service is secured with SSL.
 */
class RabbitMqAmqpDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<AmqpConnectionDetails> {

    RabbitMqAmqpDiscoveredContainerConnectionDetailsFactory() {
        super(RabbitMqDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected AmqpConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new RabbitMqAmqpDiscoveredConnectionDetails(container);
    }

    private static final class RabbitMqAmqpDiscoveredConnectionDetails implements AmqpConnectionDetails {

        private final Address address;

        private final String username;

        private final String password;

        private RabbitMqAmqpDiscoveredConnectionDetails(DiscoveredContainer container) {
            RabbitMqDevServicesProperties properties = container.properties(RabbitMqDevServicesProperties.class);
            this.address = new Address(container.host(), container.mappedPort(RabbitMqDevServicesAutoConfiguration.AMQP_PORT));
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
