package io.arconia.dev.services.redis;

import org.springframework.boot.data.redis.autoconfigure.DataRedisConnectionDetails;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;
import io.arconia.testcontainers.redis.RedisContainer;

/**
 * Provides the {@link DataRedisConnectionDetails} for connecting to a Redis dev service
 * running in a container discovered from another application.
 */
class RedisDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<DataRedisConnectionDetails> {

    RedisDiscoveredContainerConnectionDetailsFactory() {
        super(RedisDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected DataRedisConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new RedisDiscoveredConnectionDetails(container);
    }

    private static final class RedisDiscoveredConnectionDetails implements DataRedisConnectionDetails {

        private final Standalone standalone;

        private RedisDiscoveredConnectionDetails(DiscoveredContainer container) {
            this.standalone = Standalone.of(container.getHost(), container.getMappedPort(RedisContainer.REDIS_PORT));
        }

        @Override
        public Standalone getStandalone() {
            return standalone;
        }

    }

}
