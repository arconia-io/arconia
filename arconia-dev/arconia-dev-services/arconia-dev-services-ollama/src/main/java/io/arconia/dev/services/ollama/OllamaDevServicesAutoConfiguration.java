package io.arconia.dev.services.ollama;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.ollama.OllamaDevServicesAutoConfiguration.OllamaDevServicesRegistrar;

/**
 * Auto-configuration for Ollama Dev Services.
 * <p>
 * If a native Ollama connection is detected, in dev or test mode, the auto-configuration
 * will be skipped.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("ollama")
@ConditionalOnOllamaNativeUnavailable
@EnableConfigurationProperties(OllamaDevServicesProperties.class)
@Import(OllamaDevServicesRegistrar.class)
public final class OllamaDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "ollama";

    /**
     * The base URL of an Ollama service running natively on the host, on its default port.
     */
    static final String DEFAULT_OLLAMA_BASE_URL = "http://localhost:11434";

    /**
     * The connection details of the Spring AI Ollama module, which provides the service
     * connection for the Ollama container when it is on the classpath.
     */
    static final String OLLAMA_CONNECTION_DETAILS_CLASS = "org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails";

    static class OllamaDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(OllamaDevServicesProperties.CONFIG_PREFIX, OllamaDevServicesProperties.class);

            registry.registerDevService(service -> service
                    .name(SERVICE_NAME)
                    .title("Ollama")
                    .description("Inference service for running open large language models and embedding models locally.")
                    .icon("brain-circuit")
                    .properties(properties)
                    .container(ArconiaOllamaContainer.class, () -> new ArconiaOllamaContainer(properties))
                    .port(ArconiaOllamaContainer.OLLAMA_PORT));
        }

    }

}
