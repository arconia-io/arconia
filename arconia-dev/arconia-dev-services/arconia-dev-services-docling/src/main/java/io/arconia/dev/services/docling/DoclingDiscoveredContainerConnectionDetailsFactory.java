package io.arconia.dev.services.docling;

import java.net.URI;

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
            DoclingDevServicesProperties properties = container.properties(DoclingDevServicesProperties.class);
            this.baseUrl = URI.create("http://%s:%d".formatted(container.host(), container.mappedPort(DEFAULT_PORT)));
            // As for a container the application starts itself, an API key set through the
            // environment variables takes precedence over the api-key property, and the
            // api-key property is stripped of surrounding whitespace.
            String propertyApiKey = properties.getApiKey();
            this.apiKey = properties.getEnvironment().getOrDefault(API_KEY_ENVIRONMENT_VARIABLE,
                    (propertyApiKey != null) ? propertyApiKey.strip() : null);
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
