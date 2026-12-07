package io.arconia.dev.services.ollama;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionProperties;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.Environment;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

/**
 * Finds an Ollama service running natively on the host, such as the Ollama application on a
 * laptop, which the application uses instead of a container.
 */
final class OllamaNativeService {

    private static final Logger logger = LoggerFactory.getLogger(OllamaNativeService.class);

    /**
     * The base URL of an Ollama service running natively on the host, on its default port.
     */
    static final String DEFAULT_BASE_URL = "http://localhost:11434";

    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");

    private static final String OLLAMA_CONNECTION_PROPERTIES_CLASS = "org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionProperties";

    private OllamaNativeService() {
    }

    /**
     * The base URL of the native Ollama service the application uses, or null when there is
     * none: when the {@code ignore-native-service} property is set, when the base URL is the
     * address the dev service publishes its own container at, when no Ollama service answers
     * at the base URL the application is configured with, or when looking for it fails.
     */
    static @Nullable String find(Environment environment, OllamaDevServicesProperties properties) {
        if (properties.isIgnoreNativeService()) {
            logger.debug("Ignoring any Ollama native service: {}.ignore-native-service=true", OllamaDevServicesProperties.CONFIG_PREFIX);
            return null;
        }
        try {
            String baseUrl = resolveBaseUrl(environment);
            if (isDevServiceAddress(baseUrl, properties)) {
                logger.debug("Not looking for an Ollama native service at {}: the dev service publishes its container on that port.", baseUrl);
                return null;
            }
            if (!isAvailable(baseUrl)) {
                logger.debug("No Ollama native service detected at {}. The dev service will provide a container.", baseUrl);
                return null;
            }
            return baseUrl;
        } catch (Exception ex) {
            logger.debug("Failed to look for an Ollama native service. The dev service will provide a container.", ex);
            return null;
        }
    }

    /**
     * The base URL from the Spring AI Ollama connection properties if available, otherwise the
     * default address of a native Ollama service.
     */
    static String resolveBaseUrl(Environment environment) {
        if (ClassUtils.isPresent(OLLAMA_CONNECTION_PROPERTIES_CLASS, OllamaNativeService.class.getClassLoader())) {
            OllamaConnectionProperties ollamaProperties = Binder.get(environment)
                    .bindOrCreate(OllamaConnectionProperties.CONFIG_PREFIX, OllamaConnectionProperties.class);
            if (StringUtils.hasText(ollamaProperties.getBaseUrl())) {
                return ollamaProperties.getBaseUrl();
            }
        }
        return DEFAULT_BASE_URL;
    }

    /**
     * Whether the given base URL is the address the dev service publishes its own container at:
     * this machine, on the fixed port the dev service is configured with. An Ollama service
     * answering there is the container the application started earlier, kept across a DevTools
     * restart, or the one started by another application, and not a native service.
     */
    static boolean isDevServiceAddress(String baseUrl, OllamaDevServicesProperties properties) {
        if (properties.getPort() <= 0) {
            return false;
        }
        URI uri = URI.create(baseUrl);
        return uri.getPort() == properties.getPort() && uri.getHost() != null && LOCAL_HOSTS.contains(uri.getHost());
    }

    /**
     * Whether an Ollama service answers at the given base URL. Any failure, including an
     * invalid URL, counts as no service, so that the dev service provides a container instead.
     */
    static boolean isAvailable(String baseUrl) {
        try (HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(500))
                .build()) {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl))
                    .HEAD()
                    .timeout(Duration.ofSeconds(1))
                    .build();
            return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception ex) {
            return false;
        }
    }

}
