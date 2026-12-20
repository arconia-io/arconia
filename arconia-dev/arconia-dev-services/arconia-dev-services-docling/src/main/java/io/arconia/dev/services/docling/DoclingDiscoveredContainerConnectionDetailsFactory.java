package io.arconia.dev.services.docling;

import java.net.URI;

import ai.docling.testcontainers.serve.DoclingServeContainer;

import org.jspecify.annotations.Nullable;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;
import io.arconia.docling.autoconfigure.DoclingServeConnectionDetails;

/**
 * Provides the {@link DoclingServeConnectionDetails} for connecting to a Docling dev service
 * running in a container discovered from another application.
 */
class DoclingDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<DoclingServeConnectionDetails> {

    DoclingDiscoveredContainerConnectionDetailsFactory() {
        super(DoclingDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected DoclingServeConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new DoclingDiscoveredConnectionDetails(container);
    }

    private static final class DoclingDiscoveredConnectionDetails implements DoclingServeConnectionDetails {

        static final String API_KEY_ENVIRONMENT_VARIABLE = "DOCLING_SERVE_API_KEY";

        private final URI baseUrl;

        @Nullable
        private final String apiKey;

        private DoclingDiscoveredConnectionDetails(DiscoveredContainer container) {
            DoclingDevServicesProperties properties = container.getProperties(DoclingDevServicesProperties.class);
            this.baseUrl = URI.create("http://%s:%d".formatted(container.getHost(), container.getMappedPort(DEFAULT_PORT)));
            // The container is only asked how it would be configured, it is never started. The
            // environment variables are applied as for a container the application starts itself,
            // since the API key can be configured through them.
            DoclingServeContainer configuration = DoclingDevServicesAutoConfiguration.createContainer(properties);
            configuration.withEnv(properties.getEnvironment());
            this.apiKey = configuration.getEnvMap().get(API_KEY_ENVIRONMENT_VARIABLE);
        }

        @Override
        public URI getBaseUrl() {
            return baseUrl;
        }

        @Override
        @Nullable
        public String getApiKey() {
            return apiKey;
        }

    }

}
