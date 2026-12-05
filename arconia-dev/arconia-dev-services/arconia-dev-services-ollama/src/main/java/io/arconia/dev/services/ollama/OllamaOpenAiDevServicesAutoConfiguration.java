package io.arconia.dev.services.ollama;

import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;
import org.springframework.ai.model.openai.autoconfigure.OpenAiConnectionDetails;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;
import org.testcontainers.ollama.OllamaContainer;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;

/**
 * Auto-configuration for Ollama Dev Services with Spring AI OpenAI compatibility.
 * <p>
 * When the Ollama Dev Service is enabled and the Spring AI OpenAI module is on the classpath,
 * this auto-configuration provides the {@link OpenAiConnectionDetails} connecting the OpenAI
 * client to the OpenAI-compatible API of Ollama, served under {@code /v1}.
 * <p>
 * The endpoint is resolved from the Ollama container when one is available
 * (either started by this application or discovered from another application),
 * or from the native Ollama service otherwise.
 * <p>
 * The connection details take precedence over the {@code spring.ai.openai.base-url} and
 * {@code spring.ai.openai.api-key} properties, as the connection details of the other dev
 * services do. The properties of a single model, such as {@code spring.ai.openai.chat.base-url},
 * still take precedence over them, as Spring AI reads them first.
 * An application defining its own {@code OpenAiConnectionDetails} bean keeps it.
 * Set {@code arconia.dev.services.ollama.openai-compatibility.enabled=false} to opt out and keep your
 * own OpenAI configuration, without having to disable the Ollama dev service altogether.
 */
@AutoConfiguration(after = OllamaDevServicesAutoConfiguration.class, before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("ollama")
@ConditionalOnClass(name = "org.springframework.ai.model.openai.autoconfigure.OpenAiConnectionDetails")
@ConditionalOnProperty(prefix = OllamaDevServicesProperties.CONFIG_PREFIX + ".openai-compatibility", name = "enabled",
        havingValue = "true", matchIfMissing = true)
public final class OllamaOpenAiDevServicesAutoConfiguration {

    static final String API_KEY = "ollama";

    private static final String OLLAMA_BASE_URL_PROPERTY = "spring.ai.ollama.base-url";

    /**
     * The path under which Ollama serves its OpenAI-compatible API.
     */
    private static final String OPENAI_API_PATH = "/v1";

    @Bean
    @ConditionalOnMissingBean(OpenAiConnectionDetails.class)
    OllamaOpenAiConnectionDetails ollamaOpenAiConnectionDetails(BeanFactory beanFactory, Environment environment) {
        return new OllamaOpenAiConnectionDetails(() -> openAiBaseUrl(resolveOllamaEndpoint(beanFactory, environment)));
    }

    /**
     * The base URL of the OpenAI-compatible API of the given Ollama endpoint, which Ollama
     * serves under {@code /v1}. Spring AI passes the base URL to the OpenAI client as is,
     * and the client appends only the operation path, such as {@code chat/completions}.
     */
    static String openAiBaseUrl(String ollamaEndpoint) {
        String endpoint = ollamaEndpoint.endsWith("/") ? ollamaEndpoint.substring(0, ollamaEndpoint.length() - 1) : ollamaEndpoint;
        return endpoint.endsWith(OPENAI_API_PATH) ? endpoint : endpoint + OPENAI_API_PATH;
    }

    /**
     * The endpoint of the Ollama service the application uses: the container the application
     * started, or else what the Spring AI Ollama module connects to (a container discovered from
     * another application, or a native Ollama service), or else the configured or default
     * address of a native Ollama service. Several containers or connection details are
     * ambiguous, and reported as such.
     */
    private static String resolveOllamaEndpoint(BeanFactory beanFactory, Environment environment) {
        OllamaContainer container = beanFactory.getBeanProvider(OllamaContainer.class).getIfAvailable();
        if (container != null) {
            return container.getEndpoint();
        }

        if (ClassUtils.isPresent(OllamaDevServicesAutoConfiguration.OLLAMA_CONNECTION_DETAILS_CLASS, null)) {
            String baseUrl = resolveBaseUrlFromConnectionDetails(beanFactory);
            if (baseUrl != null) {
                return baseUrl;
            }
        }

        String baseUrl = environment.getProperty(OLLAMA_BASE_URL_PROPERTY);
        return StringUtils.hasText(baseUrl) ? baseUrl : OllamaDevServicesAutoConfiguration.DEFAULT_OLLAMA_BASE_URL;
    }

    /**
     * Kept in a separate method so the Spring AI Ollama types are only loaded when present.
     */
    @Nullable
    private static String resolveBaseUrlFromConnectionDetails(BeanFactory beanFactory) {
        OllamaConnectionDetails connectionDetails = beanFactory.getBeanProvider(OllamaConnectionDetails.class).getIfAvailable();
        return (connectionDetails != null) ? connectionDetails.getBaseUrl() : null;
    }

    /**
     * {@link OpenAiConnectionDetails} for the OpenAI-compatible API of the Ollama service the
     * application uses. The base URL is resolved when it is asked for, since the container is
     * only started by then.
     */
    static final class OllamaOpenAiConnectionDetails implements OpenAiConnectionDetails {

        private final Supplier<String> baseUrl;

        OllamaOpenAiConnectionDetails(Supplier<String> baseUrl) {
            this.baseUrl = baseUrl;
        }

        @Override
        public String getBaseUrl() {
            return baseUrl.get();
        }

        @Override
        public String getApiKey() {
            return API_KEY;
        }

    }

}
