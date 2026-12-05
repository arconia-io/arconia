package io.arconia.dev.services.elasticsearch;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.elasticsearch.autoconfigure.ElasticsearchConnectionDetails;
import org.springframework.boot.ssl.SslBundle;
import org.testcontainers.elasticsearch.ElasticsearchContainer;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link ElasticsearchConnectionDetails} for connecting to an Elasticsearch dev service
 * running in a container discovered from another application.
 */
class ElasticsearchDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<ElasticsearchConnectionDetails> {

    ElasticsearchDiscoveredContainerConnectionDetailsFactory() {
        super(ElasticsearchDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected ElasticsearchConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new ElasticsearchDiscoveredConnectionDetails(container);
    }

    private static final class ElasticsearchDiscoveredConnectionDetails implements ElasticsearchConnectionDetails {

        /**
         * The built-in superuser of Elasticsearch, which the password applies to.
         */
        private static final String USERNAME = "elastic";

        private static final String PASSWORD_ENVIRONMENT_VARIABLE = "ELASTIC_PASSWORD";

        private final Node node;

        @Nullable
        private final SslBundle sslBundle;

        private ElasticsearchDiscoveredConnectionDetails(DiscoveredContainer container) {
            ElasticsearchDevServicesProperties properties = container.properties(ElasticsearchDevServicesProperties.class);
            this.sslBundle = container.sslBundle();
            this.node = new Node(container.host(), container.mappedPort(ElasticsearchDevServicesAutoConfiguration.ELASTICSEARCH_DEFAULT_PORT),
                    (sslBundle != null) ? Node.Protocol.HTTPS : Node.Protocol.HTTP, USERNAME, password(properties));
        }

        private static String password(ElasticsearchDevServicesProperties properties) {
            return properties.getEnvironment().getOrDefault(PASSWORD_ENVIRONMENT_VARIABLE, ElasticsearchContainer.ELASTICSEARCH_DEFAULT_PASSWORD);
        }

        @Override
        public List<Node> getNodes() {
            return List.of(node);
        }

        @Override
        @Nullable
        public String getUsername() {
            return node.username();
        }

        @Override
        @Nullable
        public String getPassword() {
            return node.password();
        }

        @Override
        @Nullable
        public SslBundle getSslBundle() {
            return sslBundle;
        }

    }

}
