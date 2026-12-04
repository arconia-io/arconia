package io.arconia.dev.services.mongodb;

import com.mongodb.ConnectionString;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.mongodb.autoconfigure.MongoConnectionDetails;
import org.springframework.boot.ssl.SslBundle;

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

        @Nullable
        private final SslBundle sslBundle;

        private MongoDbDiscoveredConnectionDetails(DiscoveredContainer container) {
            this.connectionString = new ConnectionString("mongodb://%s:%d/test"
                    .formatted(container.host(), container.mappedPort(MongoDbDevServicesAutoConfiguration.MONGODB_PORT)));
            this.sslBundle = container.sslBundle();
        }

        @Override
        public ConnectionString getConnectionString() {
            return connectionString;
        }

        @Override
        @Nullable
        public SslBundle getSslBundle() {
            return sslBundle;
        }

    }

}
