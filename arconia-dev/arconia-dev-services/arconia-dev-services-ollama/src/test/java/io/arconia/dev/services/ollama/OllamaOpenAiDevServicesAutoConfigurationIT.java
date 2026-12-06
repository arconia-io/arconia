package io.arconia.dev.services.ollama;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.springframework.ai.model.openai.autoconfigure.OpenAiConnectionDetails;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.testcontainers.ollama.OllamaContainer;

import io.arconia.dev.services.tests.DevServiceContainers;
import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for {@link OllamaOpenAiDevServicesAutoConfiguration}.
 */
@DisabledIfDockerUnavailable
class OllamaOpenAiDevServicesAutoConfigurationIT {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    OllamaDevServicesAutoConfiguration.class,
                    OllamaOpenAiDevServicesAutoConfiguration.class))
            .withPropertyValues("arconia.dev.services.ollama.ignore-native-service=true");

    @Test
    void openAiBaseUrlResolvedFromContainer() {
        contextRunner
                .run(context -> {
                    assertThat(context).hasSingleBean(OllamaContainer.class);

                    var container = context.getBean(OllamaContainer.class);
                    try {
                        container.start();

                        var connectionDetails = context.getBean(OpenAiConnectionDetails.class);
                        String baseUrl = connectionDetails.getBaseUrl();
                        assertThat(baseUrl).isEqualTo(container.getEndpoint() + "/v1");
                        assertThat(connectionDetails.getApiKey()).isEqualTo("ollama");
                        // The OpenAI client appends the operation path to the base URL, as for the model list.
                        assertThat(get(baseUrl + "/models")).isEqualTo(200);
                    } finally {
                        container.stop();
                    }
                });
    }

    @Test
    void openAiBaseUrlResolvedFromContainerWithoutTheSpringAiOllamaModule() {
        contextRunner
                .withClassLoader(new FilteredClassLoader("org.springframework.ai.model.ollama", "org.springframework.ai.ollama"))
                .run(context -> {
                    var container = context.getBean(OllamaContainer.class);
                    try {
                        container.start();

                        var connectionDetails = context.getBean(OpenAiConnectionDetails.class);
                        assertThat(connectionDetails.getBaseUrl()).isEqualTo(container.getEndpoint() + "/v1");
                        assertThat(get(connectionDetails.getBaseUrl() + "/models")).isEqualTo(200);
                    } finally {
                        container.stop();
                    }
                });
    }

    @Test
    void openAiBaseUrlResolvedFromDiscoveredContainer() {
        OllamaDevServicesProperties properties = new OllamaDevServicesProperties();
        DevServiceContainers.awaitNoDiscoverableContainer("ollama");
        try (OllamaContainer discoveredContainer = DevServiceContainers.discoverable(
                OllamaDevServicesAutoConfiguration.createContainer(properties), properties, "ollama", "another-application")) {
            discoveredContainer.start();

            contextRunner
                    .withSystemProperties("arconia.bootstrap.mode=dev")
                    .run(context -> {
                        assertThat(context).doesNotHaveBean(OllamaContainer.class);

                        var connectionDetails = context.getBean(OpenAiConnectionDetails.class);
                        assertThat(connectionDetails.getBaseUrl())
                                .isEqualTo("http://%s:%d/v1".formatted(
                                        discoveredContainer.getHost(), discoveredContainer.getMappedPort(ArconiaOllamaContainer.OLLAMA_PORT)));
                        assertThat(connectionDetails.getApiKey()).isEqualTo("ollama");
                        // They are the ones of the discovered container, not derived from the Ollama ones.
                        assertThat(context.getBeanNamesForType(OpenAiConnectionDetails.class))
                                .containsExactly("devService.connectionDetails.ollama.openAiConnectionDetails");
                    });
        }
    }

    @Test
    void openAiConnectionDetailsNotProvidedForDiscoveredContainerWhenCompatibilityIsDisabled() {
        OllamaDevServicesProperties properties = new OllamaDevServicesProperties();
        DevServiceContainers.awaitNoDiscoverableContainer("ollama");
        try (OllamaContainer discoveredContainer = DevServiceContainers.discoverable(
                OllamaDevServicesAutoConfiguration.createContainer(properties), properties, "ollama", "another-application")) {
            discoveredContainer.start();

            contextRunner
                    .withSystemProperties("arconia.bootstrap.mode=dev")
                    .withPropertyValues("arconia.dev.services.ollama.openai-compatibility.enabled=false")
                    .run(context -> {
                        assertThat(context).doesNotHaveBean(OllamaContainer.class);
                        assertThat(context).doesNotHaveBean(OpenAiConnectionDetails.class);
                    });
        }
    }

    private static int get(String url) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            return client.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.discarding()).statusCode();
        }
    }

}
