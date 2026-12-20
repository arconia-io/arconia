package io.arconia.dev.services.neo4j;

import java.net.URI;

import org.neo4j.driver.AuthToken;
import org.neo4j.driver.AuthTokens;
import org.springframework.boot.neo4j.autoconfigure.Neo4jConnectionDetails;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link Neo4jConnectionDetails} for connecting to a Neo4j dev service
 * running in a container discovered from another application.
 */
class Neo4jDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<Neo4jConnectionDetails> {

    Neo4jDiscoveredContainerConnectionDetailsFactory() {
        super(Neo4jDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected Neo4jConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new Neo4jDiscoveredConnectionDetails(container);
    }

    private static final class Neo4jDiscoveredConnectionDetails implements Neo4jConnectionDetails {

        private final URI uri;

        private Neo4jDiscoveredConnectionDetails(DiscoveredContainer container) {
            this.uri = URI.create("bolt://%s:%d".formatted(container.getHost(),
                    container.getMappedPort(ArconiaNeo4jContainer.BOLT_PORT)));
        }

        @Override
        public URI getUri() {
            return uri;
        }

        /**
         * The container runs without authentication.
         */
        @Override
        public AuthToken getAuthToken() {
            return AuthTokens.none();
        }

    }

}
