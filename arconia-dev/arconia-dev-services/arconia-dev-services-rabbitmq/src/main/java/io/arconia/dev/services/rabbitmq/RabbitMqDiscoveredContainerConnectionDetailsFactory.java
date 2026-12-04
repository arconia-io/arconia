package io.arconia.dev.services.rabbitmq;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitConnectionDetails;
import org.springframework.boot.ssl.SslBundle;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link RabbitConnectionDetails} for a RabbitMQ dev service running in a
 * container discovered from another application, to connect to it over AMQP 0.9.1.
 */
class RabbitMqDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<RabbitConnectionDetails> {

    RabbitMqDiscoveredContainerConnectionDetailsFactory() {
        super(RabbitMqDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected RabbitConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new RabbitMqDiscoveredConnectionDetails(container);
    }

    private static final class RabbitMqDiscoveredConnectionDetails implements RabbitConnectionDetails {

        private final Address address;

        private final String username;

        private final String password;

        @Nullable
        private final SslBundle sslBundle;

        private RabbitMqDiscoveredConnectionDetails(DiscoveredContainer container) {
            RabbitMqDevServicesProperties properties = container.properties(RabbitMqDevServicesProperties.class);
            this.sslBundle = container.sslBundle();
            int port = (sslBundle != null) ? RabbitMqDevServicesAutoConfiguration.AMQPS_PORT : RabbitMqDevServicesAutoConfiguration.AMQP_PORT;
            this.address = new Address(container.host(), container.mappedPort(port));
            this.username = properties.getUsername();
            this.password = properties.getPassword();
        }

        @Override
        public String getUsername() {
            return username;
        }

        @Override
        public String getPassword() {
            return password;
        }

        @Override
        public List<Address> getAddresses() {
            return List.of(address);
        }

        @Override
        @Nullable
        public SslBundle getSslBundle() {
            return sslBundle;
        }

    }

}
