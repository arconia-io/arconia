package io.arconia.dev.ui.modules.webmvc;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link CorsPage}.
 */
class CorsPageTests {

    private static final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DispatcherServletAutoConfiguration.class, WebMvcAutoConfiguration.class))
            .withUserConfiguration(ShopConfiguration.class);

    @Test
    void rulesAreListedByPathWithWhereTheyAreDeclared() {
        contextRunner.run(context -> assertThat(rows(context)).extracting(TableRow::getId).containsExactly(
                "/products/** CORS mappings",
                "/reviews @CrossOrigin on CorsPageTests.ReviewsController#reviews",
                "/status @CrossOrigin on CorsPageTests.ProductsController#status"));
    }

    @Test
    void ruleRegisteredWithAWebMvcConfigurerShowsWhatItAllows() {
        contextRunner.run(context -> {
            TableRow row = row(rows(context), "/products/** CORS mappings");

            assertThat(texts(row)).containsExactly("/products/**", "https://shop.example.com", "GET, PUT", "CORS mappings");
            assertThat(row.getDetails()).containsExactly(
                    InfoItem.code("Allowed headers", "*"),
                    InfoItem.code("Exposed headers", "X-Shop"),
                    InfoItem.of("Credentials", "Allowed"),
                    InfoItem.of("Max age", "1800 seconds"));
        });
    }

    /**
     * Anything the annotation doesn't set falls back to what Spring allows by default, and the
     * methods are the ones of the mapping.
     */
    @Test
    void ruleDeclaredWithTheAnnotationFallsBackToTheDefaultsOfSpring() {
        contextRunner.run(context -> {
            TableRow row = row(rows(context), "/status @CrossOrigin on CorsPageTests.ProductsController#status");

            assertThat(texts(row)).containsExactly("/status", "https://status.example.com", "GET, HEAD, POST",
                    "@CrossOrigin on CorsPageTests.ProductsController#status");
            assertThat(row.getDetails()).containsExactly(
                    InfoItem.code("Allowed headers", "*"),
                    InfoItem.of("Credentials", "Not allowed"),
                    InfoItem.of("Max age", "60 seconds"),
                    InfoItem.code("Handler method", ProductsController.class.getName() + "#status"));
        });
    }

    /**
     * The annotation on a controller applies to all its methods, and the one on a method adds
     * to it.
     */
    @Test
    void annotationOnTheControllerIsCombinedWithTheOneOnTheMethod() {
        contextRunner.run(context -> assertThat(texts(row(rows(context), "/reviews @CrossOrigin on CorsPageTests.ReviewsController#reviews")))
                .containsExactly("/reviews", "https://shop.example.com, https://reviews.example.com", "GET",
                        "@CrossOrigin on CorsPageTests.ReviewsController#reviews"));
    }

    /**
     * A source of rules defined as a bean belongs to a filter, as with Spring Security, and is
     * listed under the name of the bean.
     */
    @Test
    void rulesOfASourceDefinedAsABeanAreListedToo() {
        contextRunner
                .withBean("partnersCors", UrlBasedCorsConfigurationSource.class, () -> {
                    CorsConfiguration configuration = new CorsConfiguration();
                    configuration.addAllowedOrigin("https://partner.example.com");
                    configuration.addAllowedMethod("GET");
                    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
                    source.registerCorsConfiguration("/partners/**", configuration);
                    return source;
                })
                .run(context -> assertThat(texts(row(rows(context), "/partners/** Bean partnersCors")))
                        .containsExactly("/partners/**", "https://partner.example.com", "GET", "Bean partnersCors"));
    }

    @Test
    void countIsTheNumberOfRows() {
        contextRunner.run(context -> assertThat(new CorsPage(context.getSourceApplicationContext()).count()).isEqualTo(rows(context).size()));
    }

    private static List<TableRow> rows(AssertableWebApplicationContext context) {
        return new CorsPage(context.getSourceApplicationContext()).page().getRows().get();
    }

    private static TableRow row(List<TableRow> rows, String id) {
        return rows.stream().filter(row -> row.getId().equals(id)).findFirst().orElseThrow();
    }

    private static List<String> texts(TableRow row) {
        return row.getCells().stream().map(TableCell::text).toList();
    }

    @Configuration(proxyBeanMethods = false)
    @Import({ ProductsController.class, ReviewsController.class })
    static class ShopConfiguration {

        @Bean
        WebMvcConfigurer shopCors() {
            return new WebMvcConfigurer() {

                @Override
                public void addCorsMappings(CorsRegistry registry) {
                    registry.addMapping("/products/**").allowedOrigins("https://shop.example.com").allowedMethods("GET", "PUT")
                            .exposedHeaders("X-Shop").allowCredentials(true);
                }

            };
        }

    }

    @RestController
    static class ProductsController {

        @GetMapping("/products")
        String products() {
            return "products";
        }

        @CrossOrigin(origins = "https://status.example.com", maxAge = 60)
        @RequestMapping("/status")
        String status() {
            return "open";
        }

    }

    @RestController
    @CrossOrigin(origins = "https://shop.example.com")
    static class ReviewsController {

        @CrossOrigin(origins = "https://reviews.example.com")
        @GetMapping("/reviews")
        String reviews() {
            return "reviews";
        }

    }

}
