package io.arconia.dev.services.rabbitmq;

import org.junit.jupiter.api.Test;
import org.springframework.boot.amqp.autoconfigure.AmqpConnectionDetails;
import org.springframework.boot.ssl.SslBundle;

import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.AMQP_MAPPED_PORT;
import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.HOST;
import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.credentials;
import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.discoveredContainer;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link RabbitMqAmqpDiscoveredContainerConnectionDetailsFactory}.
 */
class RabbitMqAmqpDiscoveredContainerConnectionDetailsFactoryTests {

    private final RabbitMqAmqpDiscoveredContainerConnectionDetailsFactory factory = new RabbitMqAmqpDiscoveredContainerConnectionDetailsFactory();

    @Test
    void connectionDetailsUseTheAmqpPort() {
        AmqpConnectionDetails connectionDetails = factory.getConnectionDetails(discoveredContainer(credentials("user", "secret"), null));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getAddress()).isEqualTo(new AmqpConnectionDetails.Address(HOST, AMQP_MAPPED_PORT));
        assertThat(connectionDetails.getUsername()).isEqualTo("user");
        assertThat(connectionDetails.getPassword()).isEqualTo("secret");
    }

    @Test
    void connectionDetailsKeepUsingTheAmqpPortWithSsl() {
        AmqpConnectionDetails connectionDetails = factory.getConnectionDetails(discoveredContainer(new RabbitMqDevServicesProperties(), SslBundle.of(null)));

        // These connection details have no SSL support, so they don't use the AMQPS port.
        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getAddress()).isEqualTo(new AmqpConnectionDetails.Address(HOST, AMQP_MAPPED_PORT));
    }

}
