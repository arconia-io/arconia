package io.arconia.dev.services.mongodb.atlas;

import com.mongodb.ConnectionString;

import org.springframework.boot.mongodb.autoconfigure.MongoConnectionDetails;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link MongoConnectionDetails} for connecting to a MongoDB dev service
 * running in a container discovered from another application.
 */
class MongoDbAtlasDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<MongoConnectionDetails> {

    MongoDbAtlasDiscoveredContainerConnectionDetailsFactory() {
        super(MongoDbAtlasDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected MongoConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new MongoDbAtlasDiscoveredConnectionDetails(container);
    }

    private static final class MongoDbAtlasDiscoveredConnectionDetails implements MongoConnectionDetails {

        private final ConnectionString connectionString;

        private MongoDbAtlasDiscoveredConnectionDetails(DiscoveredContainer container) {
            this.connectionString = new ConnectionString("mongodb://%s:%d/test?directConnection=true"
                    .formatted(container.getHost(), container.getMappedPort(MongoDbAtlasDevServicesAutoConfiguration.MONGODB_PORT)));
        }

        @Override
        public ConnectionString getConnectionString() {
            return connectionString;
        }

    }

}
