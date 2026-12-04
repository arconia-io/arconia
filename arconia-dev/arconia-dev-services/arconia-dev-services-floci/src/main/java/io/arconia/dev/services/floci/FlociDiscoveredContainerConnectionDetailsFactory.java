package io.arconia.dev.services.floci;

import java.net.URI;

import io.awspring.cloud.autoconfigure.core.AwsConnectionDetails;

import io.floci.testcontainers.FlociContainer;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link AwsConnectionDetails} for connecting to a Floci dev service
 * running in a container discovered from another application.
 */
class FlociDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<AwsConnectionDetails> {

    FlociDiscoveredContainerConnectionDetailsFactory() {
        super(FlociDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected AwsConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new FlociDiscoveredConnectionDetails(container);
    }

    private static final class FlociDiscoveredConnectionDetails implements AwsConnectionDetails {

        private final URI endpoint;

        private final String region;

        private final String accessKey;

        private final String secretKey;

        private FlociDiscoveredConnectionDetails(DiscoveredContainer container) {
            FlociDevServicesProperties properties = container.properties(FlociDevServicesProperties.class);
            // The container is only asked how it would be configured, it is never started. The
            // environment variables are applied as for a container the application starts itself,
            // since the region can be configured through them.
            FlociContainer configuration = FlociDevServicesAutoConfiguration.createContainer(properties);
            configuration.withEnv(properties.getEnvironment());
            this.endpoint = URI.create("http://%s:%d".formatted(container.host(), container.mappedPort(FlociContainer.PORT)));
            this.region = configuration.getRegion();
            this.accessKey = configuration.getAccessKey();
            this.secretKey = configuration.getSecretKey();
        }

        @Override
        public URI getEndpoint() {
            return endpoint;
        }

        @Override
        public String getRegion() {
            return region;
        }

        @Override
        public String getAccessKey() {
            return accessKey;
        }

        @Override
        public String getSecretKey() {
            return secretKey;
        }

    }

}
