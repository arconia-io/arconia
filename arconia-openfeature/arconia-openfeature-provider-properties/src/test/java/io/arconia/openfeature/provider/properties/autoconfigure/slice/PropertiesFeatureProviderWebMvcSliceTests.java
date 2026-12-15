package io.arconia.openfeature.provider.properties.autoconfigure.slice;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.arconia.openfeature.gate.FeatureGate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests that the flags defined in the configuration decide in a Web MVC test slice.
 */
@WebMvcTest(properties = { "arconia.openfeature.flags.book-management.enabled=true", "arconia.openfeature.flags.reporting.enabled=false" })
class PropertiesFeatureProviderWebMvcSliceTests {

    @Autowired
    MockMvcTester mvc;

    @Test
    void whenFlagEnabledInPropertiesThenGatedEndpointAnswers() {
        assertThat(mvc.get().uri("/books")).hasStatusOk().hasBodyTextEqualTo("books");
    }

    @Test
    void whenFlagDisabledInPropertiesThenGatedEndpointIsNotFound() {
        assertThat(mvc.get().uri("/reports")).hasStatus(404);
    }

    @Test
    void whenFlagNotDefinedThenGatedEndpointIsNotFound() {
        assertThat(mvc.get().uri("/orders")).hasStatus(404);
    }

    @SpringBootApplication
    static class TestApplication {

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

            @GetMapping("/orders")
            @FeatureGate("order-management")
            String orders() {
                return "orders";
            }

        }

    }

}
