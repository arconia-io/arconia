package io.arconia.dev.services.ollama;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;
import org.testcontainers.containers.ContainerState;

/**
 * Pulls the models the application needs into the Ollama service it uses: a container it
 * started, a container it discovered, or a native service.
 */
final class OllamaModels {

    private static final Logger logger = LoggerFactory.getLogger(OllamaModels.class);

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    /**
     * How long to wait for Ollama to tell whether it has a model, which it answers from its
     * own model store.
     */
    private static final Duration SHOW_TIMEOUT = Duration.ofSeconds(30);

    private OllamaModels() {
    }

    /**
     * Pull the configured models into the given container, whether the application started it
     * or discovered it.
     */
    static void pullMissing(ContainerState container, OllamaDevServicesProperties properties) {
        pullMissing("http://%s:%d".formatted(container.getHost(), container.getMappedPort(ArconiaOllamaContainer.OLLAMA_PORT)), properties);
    }

    /**
     * Pull the configured models the Ollama service at the given base URL doesn't have yet,
     * one at a time, through the Ollama API. A model the service already has, as with a reused
     * container, a mounted model store, a container another application pulled it into, or a
     * native service, is not pulled again, so that the service is ready without reaching the
     * model registry.
     */
    static void pullMissing(String baseUrl, OllamaDevServicesProperties properties) {
        List<String> models = properties.getModels().stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .toList();
        if (models.isEmpty()) {
            return;
        }
        String endpoint = StringUtils.trimTrailingCharacter(baseUrl, '/');
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build()) {
            for (String model : models) {
                pullIfMissing(client, endpoint, model, properties.getPullTimeout());
            }
        }
    }

    private static void pullIfMissing(HttpClient client, String endpoint, String model, Duration pullTimeout) {
        try {
            if (send(client, endpoint + "/api/show", model, SHOW_TIMEOUT).statusCode() == 200) {
                logger.debug("Ollama model {} is already available", model);
                return;
            }
        } catch (HttpTimeoutException ex) {
            throw new IllegalStateException("Checking whether Ollama has model '%s' didn't complete within %s"
                    .formatted(model, SHOW_TIMEOUT), ex);
        }
        logger.info("Pulling Ollama model: {}. The first pull can take a while.", model);
        HttpResponse<String> response;
        try {
            response = send(client, endpoint + "/api/pull", model, pullTimeout);
        } catch (HttpTimeoutException ex) {
            throw new IllegalStateException(("Pulling Ollama model '%s' didn't complete within %s. Increase the "
                    + "'%s.pull-timeout' property, or keep the pulled models in a mounted model store.")
                    .formatted(model, pullTimeout, OllamaDevServicesProperties.CONFIG_PREFIX), ex);
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Error pulling Ollama model '%s': %s".formatted(model, response.body()));
        }
        logger.info("Pulled Ollama model: {}", model);
    }

    /**
     * Send a request for the given model to the Ollama API and wait for the whole response.
     * A pull responds once the model is downloaded. A request that doesn't complete within the
     * timeout is reported to the caller, which knows what was waited for.
     */
    private static HttpResponse<String> send(HttpClient client, String url, String model, Duration timeout) throws HttpTimeoutException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(model)))
                .build();
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (HttpTimeoutException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IllegalStateException("Error calling the Ollama API for model '%s'".formatted(model), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while calling the Ollama API for model '%s'".formatted(model), ex);
        }
    }

    /**
     * The JSON body of a request for the given model, asking for a single response rather
     * than a stream of progress updates.
     */
    private static String requestBody(String model) {
        String escapedModel = model.replace("\\", "\\\\").replace("\"", "\\\"");
        return """
                {
                  "model": "%s",
                  "stream": false
                }
                """.formatted(escapedModel);
    }

}
