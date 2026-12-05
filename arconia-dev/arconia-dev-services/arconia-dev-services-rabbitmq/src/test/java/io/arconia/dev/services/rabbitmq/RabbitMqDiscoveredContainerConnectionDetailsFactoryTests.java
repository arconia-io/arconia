package io.arconia.dev.services.rabbitmq;

import org.junit.jupiter.api.Test;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitConnectionDetails;

import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.AMQP_MAPPED_PORT;
import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.HOST;
import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.credentials;
import static io.arconia.dev.services.rabbitmq.RabbitMqDiscoveredContainers.discoveredContainer;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link RabbitMqDiscoveredContainerConnectionDetailsFactory}.
 */
class RabbitMqDiscoveredContainerConnectionDetailsFactoryTests {

    private final RabbitMqDiscoveredContainerConnectionDetailsFactory factory = new RabbitMqDiscoveredContainerConnectionDetailsFactory();

    @Test
    void connectionDetailsUseTheAmqpPort() {
        RabbitConnectionDetails connectionDetails = factory.getConnectionDetails(discoveredContainer(credentials("user", "secret")));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getAddresses()).singleElement().satisfies(address -> {
            assertThat(address.host()).isEqualTo(HOST);
            assertThat(address.port()).isEqualTo(AMQP_MAPPED_PORT);
        });
        assertThat(connectionDetails.getUsername()).isEqualTo("user");
        assertThat(connectionDetails.getPassword()).isEqualTo("secret");
        assertThat(connectionDetails.getSslBundle()).isNull();
    }

}
