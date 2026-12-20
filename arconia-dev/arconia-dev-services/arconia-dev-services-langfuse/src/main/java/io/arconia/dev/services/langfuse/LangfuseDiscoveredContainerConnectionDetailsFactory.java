package io.arconia.dev.services.langfuse;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp.OtlpTracingConnectionDetails;
import io.arconia.testcontainers.langfuse.LangfuseContainer;

/**
 * Provides the {@link OtlpTracingConnectionDetails} for a Langfuse dev service running in a
 * container discovered from another application.
 * <p>
 * The API keys are the ones configured for this application, through the properties or the
 * environment variables of the dev service, which must match the ones of the discovered
 * Langfuse instance.
 */
class LangfuseDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<OtlpTracingConnectionDetails> {

    LangfuseDiscoveredContainerConnectionDetailsFactory() {
        super(LangfuseDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected OtlpTracingConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new LangfuseDiscoveredConnectionDetails(container);
    }

    private static final class LangfuseDiscoveredConnectionDetails implements OtlpTracingConnectionDetails {

        private final String tracesUrl;

        private final Map<String, String> headers;

        private LangfuseDiscoveredConnectionDetails(DiscoveredContainer container) {
            LangfuseDevServicesProperties properties = container.getProperties(LangfuseDevServicesProperties.class);
            this.tracesUrl = "http://%s:%d%s%s".formatted(container.getHost(), container.getMappedPort(LangfuseContainer.HTTP_PORT),
                    LangfuseContainer.OTLP_PATH, TRACES_PATH);
            // As for a container the application starts itself, API keys set through the
            // environment variables take precedence over the public-key and secret-key properties.
            String publicKey = properties.getEnvironment().getOrDefault(
                    LangfuseDevServicesAutoConfiguration.PUBLIC_KEY_ENVIRONMENT_VARIABLE, properties.getPublicKey());
            String secretKey = properties.getEnvironment().getOrDefault(
                    LangfuseDevServicesAutoConfiguration.SECRET_KEY_ENVIRONMENT_VARIABLE, properties.getSecretKey());
            String credentials = publicKey + ":" + secretKey;
            this.headers = Map.of(
                    "Authorization", "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8)),
                    LangfuseContainer.OTLP_INGESTION_VERSION_HEADER, LangfuseContainer.OTLP_INGESTION_VERSION);
        }

        @Override
        public String getTracesUrl(Protocol protocol) {
            return switch (protocol) {
                case HTTP_PROTOBUF -> tracesUrl;
                case GRPC -> throw new IllegalStateException(
                        "Langfuse doesn't support OTLP over gRPC. Use the HTTP/Protobuf protocol instead.");
            };
        }

        @Override
        public Map<String, String> getHeaders() {
            return headers;
        }

    }

}
