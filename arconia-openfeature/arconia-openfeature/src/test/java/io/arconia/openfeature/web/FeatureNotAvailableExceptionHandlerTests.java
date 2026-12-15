package io.arconia.openfeature.web;

import dev.openfeature.sdk.FeatureProvider;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.arconia.openfeature.TestFeatureProvider;
import io.arconia.openfeature.gate.FeatureGate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for {@link FeatureNotAvailableExceptionHandler}.
 */
@SpringBootTest
@AutoConfigureMockMvc
class FeatureNotAvailableExceptionHandlerTests {

    @Autowired
    MockMvcTester mvc;

    @Test
    void whenFlagOffThenRespondWithNotFoundAndNoFlagKey() {
        assertThat(mvc.get().uri("/reports")).hasStatus(404)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {
                            "status": 404,
                            "title": "Not Found",
                            "detail": "The requested feature is not available"
                        }
                        """)
                .asString().doesNotContain("reporting");
    }

    @Test
    void whenFlagOnThenRespondNormally() {
        assertThat(mvc.get().uri("/books")).hasStatusOk().hasBodyTextEqualTo("books");
    }

    @SpringBootApplication
    static class TestApplication {

        @Bean
        FeatureProvider featureProvider() {
            return new TestFeatureProvider("test").flag("book-management", true).flag("reporting", false);
        }

        @RestController
        static class GuardedController {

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

        }

        @RestControllerAdvice
        static class CatchAllHandler {

            @ExceptionHandler(Exception.class)
            String handle(Exception exception) {
                throw new IllegalStateException("The catch-all handler must not handle a feature that is off", exception);
            }

        }

    }

}
