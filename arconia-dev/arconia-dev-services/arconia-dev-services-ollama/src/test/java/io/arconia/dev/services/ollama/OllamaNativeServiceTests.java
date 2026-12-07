package io.arconia.dev.services.ollama;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OllamaNativeService}.
 */
class OllamaNativeServiceTests {

    @Test
    void foundWhenOllamaAnswersAtTheConfiguredBaseUrl() throws Exception {
        try (var ollama = FakeOllamaService.start()) {
            var environment = new MockEnvironment().withProperty("spring.ai.ollama.base-url", ollama.baseUrl());

            assertThat(OllamaNativeService.find(environment, new OllamaDevServicesProperties())).isEqualTo(ollama.baseUrl());
        }
    }

    @Test
    void notFoundWhenNothingAnswers() throws Exception {
        String baseUrl;
        try (var ollama = FakeOllamaService.start()) {
            baseUrl = ollama.baseUrl();
        }
        var environment = new MockEnvironment().withProperty("spring.ai.ollama.base-url", baseUrl);

        assertThat(OllamaNativeService.find(environment, new OllamaDevServicesProperties())).isNull();
    }

    @Test
    void notFoundWhenIgnoredEvenIfOllamaAnswers() throws Exception {
        try (var ollama = FakeOllamaService.start()) {
            var environment = new MockEnvironment().withProperty("spring.ai.ollama.base-url", ollama.baseUrl());
            var properties = new OllamaDevServicesProperties();
            properties.setIgnoreNativeService(true);

            assertThat(OllamaNativeService.find(environment, properties)).isNull();
        }
    }

    @Test
    void notFoundWhenOllamaAnswersOnTheFixedPortOfTheDevService() throws Exception {
        try (var ollama = FakeOllamaService.start()) {
            var environment = new MockEnvironment().withProperty("spring.ai.ollama.base-url", ollama.baseUrl());
            var properties = new OllamaDevServicesProperties();
            properties.setPort(URI.create(ollama.baseUrl()).getPort());

            assertThat(OllamaNativeService.find(environment, properties)).isNull();
        }
    }

    @Test
    void devServiceAddressIsThisMachineOnTheFixedPort() {
        var properties = new OllamaDevServicesProperties();
        properties.setPort(11434);

        assertThat(OllamaNativeService.isDevServiceAddress("http://localhost:11434", properties)).isTrue();
        assertThat(OllamaNativeService.isDevServiceAddress("http://127.0.0.1:11434", properties)).isTrue();
        assertThat(OllamaNativeService.isDevServiceAddress("http://localhost:11435", properties)).isFalse();
        assertThat(OllamaNativeService.isDevServiceAddress("http://ollama.example.com:11434", properties)).isFalse();
        assertThat(OllamaNativeService.isDevServiceAddress("http://localhost:11434", new OllamaDevServicesProperties())).isFalse();
    }

    @Test
    void notFoundWhenTheBaseUrlIsInvalid() {
        var environment = new MockEnvironment().withProperty("spring.ai.ollama.base-url", "not a url");

        assertThat(OllamaNativeService.find(environment, new OllamaDevServicesProperties())).isNull();
    }

    @Test
    void baseUrlIsTheSpringAiOneWhenConfigured() {
        var environment = new MockEnvironment().withProperty("spring.ai.ollama.base-url", "http://custom-host:8080");

        assertThat(OllamaNativeService.resolveBaseUrl(environment)).isEqualTo("http://custom-host:8080");
    }

    @Test
    void baseUrlIsTheDefaultOneOtherwise() {
        assertThat(OllamaNativeService.resolveBaseUrl(new MockEnvironment())).isEqualTo("http://localhost:11434");
    }

    @Test
    void notAvailableWhenTheServiceAnswersWithAnError() throws Exception {
        try (var server = FakeOllamaService.answering(404)) {
            assertThat(OllamaNativeService.isAvailable(server.baseUrl())).isFalse();
        }
    }

}
