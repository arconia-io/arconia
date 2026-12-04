package io.arconia.dev.services.ollama;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;

import com.github.dockerjava.api.command.InspectContainerResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.StringUtils;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.ollama.OllamaContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * An {@link OllamaContainer} configured for use with Arconia Dev Services.
 */
final class ArconiaOllamaContainer extends OllamaContainer {

    private static final Logger logger = LoggerFactory.getLogger(ArconiaOllamaContainer.class);

    private final OllamaDevServicesProperties properties;

    static final String COMPATIBLE_IMAGE_NAME = "ollama/ollama";

    static final int OLLAMA_PORT = 11434;

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    /**
     * How long to wait for Ollama to tell whether it has a model, which it answers from its
     * own model store.
     */
    private static final Duration SHOW_TIMEOUT = Duration.ofSeconds(30);

    public ArconiaOllamaContainer(OllamaDevServicesProperties properties) {
        super(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME));
        this.properties = properties;

        // Workaround for https://github.com/testcontainers/testcontainers-java/issues/9287
        // OllamaContainer assumes the nvidia runtime works if listed in docker info,
        // but Docker Desktop may inject a phantom nvidia runtime via WSL even without an NVIDIA GPU.
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            this.withCreateContainerCmdModifier(cmd -> {
                if (cmd.getHostConfig() != null) {
                    cmd.getHostConfig().withDeviceRequests(List.of());
                }
            });
        }

        // Testcontainers uses a shared wait strategy instance across all containers.
        // OllamaContainer doesn't set a wait strategy of its own, so when we customize
        // the startup timeout, it will be applied to all containers. Hence, we must
        // provide an explicit wait strategy.
        this.waitingFor(Wait.defaultWaitStrategy());
    }

    @Override
    protected void containerIsStarted(InspectContainerResponse containerInfo) {
        super.containerIsStarted(containerInfo);
        pullMissingModels();
    }

    /**
     * Pull the configured models the container doesn't have yet, one at a time, through the
     * Ollama API. A model already in the container, as with a reused container or a mounted
     * model store, is not pulled again, so that the container starts without reaching the
     * model registry.
     */
    void pullMissingModels() {
        List<String> models = properties.getModels().stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .toList();
        if (models.isEmpty()) {
            return;
        }
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build()) {
            for (String model : models) {
                pullModelIfMissing(client, model);
            }
        }
    }

    private void pullModelIfMissing(HttpClient client, String model) {
        try {
            if (send(client, "/api/show", model, SHOW_TIMEOUT).statusCode() == 200) {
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
            response = send(client, "/api/pull", model, properties.getPullTimeout());
        } catch (HttpTimeoutException ex) {
            throw new IllegalStateException(("Pulling Ollama model '%s' didn't complete within %s. Increase the "
                    + "'%s.pull-timeout' property, or keep the pulled models in a mounted model store.")
                    .formatted(model, properties.getPullTimeout(), OllamaDevServicesProperties.CONFIG_PREFIX), ex);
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
    private HttpResponse<String> send(HttpClient client, String path, String model, Duration timeout) throws HttpTimeoutException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(getEndpoint() + path))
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
