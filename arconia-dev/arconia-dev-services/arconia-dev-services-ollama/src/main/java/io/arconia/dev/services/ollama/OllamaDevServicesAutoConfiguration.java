package io.arconia.dev.services.ollama;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.util.function.ThrowingConsumer;
import org.testcontainers.containers.ContainerState;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.ollama.OllamaDevServicesAutoConfiguration.OllamaDevServicesRegistrar;

/**
 * Auto-configuration for Ollama Dev Services.
 * <p>
 * If an Ollama service is running natively on the host, the application uses it instead of
 * a container, and the models the application lists are pulled into it.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("ollama")
@EnableConfigurationProperties(OllamaDevServicesProperties.class)
@Import(OllamaDevServicesRegistrar.class)
public final class OllamaDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "ollama";

    /**
     * The connection details of the Spring AI Ollama module, which provides the service
     * connection for the Ollama container when it is on the classpath.
     */
    static final String OLLAMA_CONNECTION_DETAILS_CLASS = "org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails";

    static ArconiaOllamaContainer createContainer(OllamaDevServicesProperties properties) {
        return new ArconiaOllamaContainer(properties, initializer(properties));
    }

    /**
     * What brings an Ollama container to the state the application needs, whether the
     * application started it or discovered it: the configured models.
     */
    static ThrowingConsumer<ContainerState> initializer(OllamaDevServicesProperties properties) {
        return container -> OllamaModels.pullMissing(container, properties);
    }

    /**
     * The Spring AI property that makes Spring AI pull the models the application is configured
     * with when Ollama doesn't have them. Spring AI never pulls them by default.
     */
    static final String PULL_MODEL_STRATEGY_PROPERTY = "spring.ai.ollama.init.pull-model-strategy";

    static class OllamaDevServicesRegistrar extends DevServicesRegistrar {

        private static final Logger logger = LoggerFactory.getLogger(OllamaDevServicesRegistrar.class);

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(OllamaDevServicesProperties.CONFIG_PREFIX, OllamaDevServicesProperties.class);

            // Make Spring AI pull the models it needs into whichever Ollama service the application uses,
            // unless the application configures otherwise.
            setDefaultProperty(PULL_MODEL_STRATEGY_PROPERTY, "when_missing");

            // A native Ollama service is used instead of a container, with the models the application lists.
            String nativeBaseUrl = OllamaNativeService.find(environment, properties);
            if (nativeBaseUrl != null) {
                logger.info("Dev Service '{}' uses the Ollama native service at {} instead of a container", SERVICE_NAME, nativeBaseUrl);
                OllamaModels.pullMissing(nativeBaseUrl, properties);
                return;
            }

            registry.registerDevService(service -> service
                    .name(SERVICE_NAME)
                    .title("Ollama")
                    .description("Inference service for running open large language models and embedding models locally.")
                    .icon("brain-circuit")
                    .properties(properties)
                    .container(ArconiaOllamaContainer.class, () -> createContainer(properties))
                    .port(ArconiaOllamaContainer.OLLAMA_PORT)
                    .initializer(initializer(properties)));
        }

    }

}
