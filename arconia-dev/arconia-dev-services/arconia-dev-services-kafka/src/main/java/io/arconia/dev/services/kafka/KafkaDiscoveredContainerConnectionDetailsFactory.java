package io.arconia.dev.services.kafka;

import java.util.List;

import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link KafkaConnectionDetails} for connecting to a Kafka dev service
 * running in a container discovered from another application.
 */
class KafkaDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<KafkaConnectionDetails> {

    KafkaDiscoveredContainerConnectionDetailsFactory() {
        super(KafkaDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected KafkaConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new KafkaDiscoveredConnectionDetails(container);
    }

    private static final class KafkaDiscoveredConnectionDetails implements KafkaConnectionDetails {

        private final List<String> bootstrapServers;

        private KafkaDiscoveredConnectionDetails(DiscoveredContainer container) {
            this.bootstrapServers = List.of("%s:%d".formatted(container.getHost(),
                    container.getMappedPort(KafkaDevServicesAutoConfiguration.KAFKA_PORT)));
        }

        @Override
        public List<String> getBootstrapServers() {
            return bootstrapServers;
        }

        @Override
        public String getSecurityProtocol() {
            // The listener the dev service container publishes is in plaintext,
            // as Spring Boot reports for a container this application started itself.
            return "PLAINTEXT";
        }

    }

}
