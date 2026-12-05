package io.arconia.dev.services.neo4j;

import java.net.URI;

import org.neo4j.driver.AuthToken;
import org.neo4j.driver.AuthTokens;
import org.springframework.boot.neo4j.autoconfigure.Neo4jConnectionDetails;
import org.springframework.util.StringUtils;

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

        private final AuthToken authToken;

        private Neo4jDiscoveredConnectionDetails(DiscoveredContainer container) {
            this.uri = URI.create("bolt://%s:%d".formatted(container.host(),
                    container.mappedPort(ArconiaNeo4jContainer.BOLT_PORT)));
            // With an empty password, the container runs without authentication.
            String password = container.properties(Neo4jDevServicesProperties.class).getPassword();
            this.authToken = StringUtils.hasLength(password) ? AuthTokens.basic(ArconiaNeo4jContainer.USERNAME, password)
                    : AuthTokens.none();
        }

        @Override
        public URI getUri() {
            return uri;
        }

        @Override
        public AuthToken getAuthToken() {
            return authToken;
        }

    }

}
