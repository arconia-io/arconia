package io.arconia.dev.services.rabbitmq;

import org.junit.jupiter.api.Test;
import org.springframework.boot.amqp.rabbitmq.autoconfigure.AmqpRabbitConnectionDetails;
import org.springframework.boot.ssl.SslBundle;

import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.AMQPS_MAPPED_PORT;
import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.AMQP_MAPPED_PORT;
import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.HOST;
import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.credentials;
import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.discoveredContainer;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link RabbitMqAmqpRabbitDiscoveredContainerConnectionDetailsFactory}.
 */
class RabbitMqAmqpRabbitDiscoveredContainerConnectionDetailsFactoryTests {

    private final RabbitMqAmqpRabbitDiscoveredContainerConnectionDetailsFactory factory = new RabbitMqAmqpRabbitDiscoveredContainerConnectionDetailsFactory();

    @Test
    void connectionDetailsUseTheAmqpPortWithoutSsl() {
        AmqpRabbitConnectionDetails connectionDetails = factory.getConnectionDetails(discoveredContainer(credentials("user", "secret"), null));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getAddress()).isEqualTo(new AmqpRabbitConnectionDetails.Address(HOST, AMQP_MAPPED_PORT));
        assertThat(connectionDetails.getUsername()).isEqualTo("user");
        assertThat(connectionDetails.getPassword()).isEqualTo("secret");
        assertThat(connectionDetails.getSslBundle()).isNull();
    }

    @Test
    void connectionDetailsUseTheAmqpsPortWithSsl() {
        SslBundle sslBundle = SslBundle.of(null);

        AmqpRabbitConnectionDetails connectionDetails = factory.getConnectionDetails(discoveredContainer(new RabbitMqDevServicesProperties(), sslBundle));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getAddress()).isEqualTo(new AmqpRabbitConnectionDetails.Address(HOST, AMQPS_MAPPED_PORT));
        assertThat(connectionDetails.getSslBundle()).isSameAs(sslBundle);
    }

}
