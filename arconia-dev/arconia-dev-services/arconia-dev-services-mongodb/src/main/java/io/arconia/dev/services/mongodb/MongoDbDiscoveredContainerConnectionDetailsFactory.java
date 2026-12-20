package io.arconia.dev.services.mongodb;

import com.mongodb.ConnectionString;

import org.springframework.boot.mongodb.autoconfigure.MongoConnectionDetails;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link MongoConnectionDetails} for connecting to a MongoDB dev service
 * running in a container discovered from another application.
 */
class MongoDbDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<MongoConnectionDetails> {

    MongoDbDiscoveredContainerConnectionDetailsFactory() {
        super(MongoDbDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected MongoConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new MongoDbDiscoveredConnectionDetails(container);
    }

    private static final class MongoDbDiscoveredConnectionDetails implements MongoConnectionDetails {

        private final ConnectionString connectionString;

        private MongoDbDiscoveredConnectionDetails(DiscoveredContainer container) {
            this.connectionString = new ConnectionString("mongodb://%s:%d/test"
                    .formatted(container.getHost(), container.getMappedPort(MongoDbDevServicesAutoConfiguration.MONGODB_PORT)));
        }

        @Override
        public ConnectionString getConnectionString() {
            return connectionString;
        }

    }

}
