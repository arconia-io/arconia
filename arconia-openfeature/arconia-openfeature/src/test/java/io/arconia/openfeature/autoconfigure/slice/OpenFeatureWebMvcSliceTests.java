package io.arconia.openfeature.autoconfigure.slice;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.FeatureProvider;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.arconia.openfeature.TestFeatureProvider;
import io.arconia.openfeature.gate.FeatureGate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests that OpenFeature is part of the Web MVC test slice, so that a slice test behaves
 * like the application.
 */
@WebMvcTest
class OpenFeatureWebMvcSliceTests {

    @Autowired
    MockMvcTester mvc;

    @Test
    void whenFlagOnThenGatedEndpointAnswers() {
        assertThat(mvc.get().uri("/books")).hasStatusOk().hasBodyTextEqualTo("books");
    }

    @Test
    void whenFlagOffThenGatedEndpointIsNotFound() {
        assertThat(mvc.get().uri("/reports")).hasStatus(404);
    }

    @Test
    void whenControllerUsesTheClientThenItIsAvailable() {
        assertThat(mvc.get().uri("/banner")).hasStatusOk().hasBodyTextEqualTo("Hello");
    }

    @SpringBootApplication
    static class TestApplication {

        @Bean
        FeatureProvider featureProvider() {
            return new TestFeatureProvider("test").flag("book-management", true).flag("reporting", false).flag("banner", "Hello");
        }

        @RestController
        static class GuardedController {

            private final Client client;

            GuardedController(Client client) {
                this.client = client;
            }

            @GetMapping("/books")
            @FeatureGate("book-management")
            String books() {
                return "books";
            }

            @GetMapping("/reports")
            @FeatureGate("reporting")
            String reports() {
                return "reports";
            }

            @GetMapping("/banner")
            String banner() {
                return client.getStringValue("banner", "default");
            }

        }

    }

}
