package io.arconia.dev.ui.modules.webmvc;

import java.util.Comparator;
import java.util.List;

import jakarta.servlet.ServletException;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletPath;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockServletConfig;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.function.RouterFunction;
import org.springframework.web.servlet.function.RouterFunctions;
import org.springframework.web.servlet.function.ServerResponse;

import io.arconia.dev.ui.api.BadgeEmphasis;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link RequestMappingsPage}, with the mappings of {@link ProductsController}, a
 * route written as a function, and the paths Spring Boot maps for static resources.
 */
class RequestMappingsPageTests {

    private static final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DispatcherServletAutoConfiguration.class, WebMvcAutoConfiguration.class))
            .withUserConfiguration(ShopConfiguration.class);

    @Test
    void mappingsOfAControllerAreListedByPathAndMethod() {
        contextRunner.run(context -> {
            List<TableRow> rows = rows(context);

            assertThat(texts(row(rows, "GET /products"))).containsExactly("/products", "GET", "ProductsController#products", "Application");
            assertThat(texts(row(rows, "GET /catalog"))).containsExactly("/catalog", "GET", "ProductsController#products", "Application");
            assertThat(texts(row(rows, "PUT /products/{id}"))).containsExactly("/products/{id}", "PUT", "ProductsController#change", "Application");
            assertThat(texts(row(rows, "PATCH /products/{id}"))).containsExactly("/products/{id}", "PATCH", "ProductsController#change", "Application");
            assertThat(texts(row(rows, "Any /status"))).containsExactly("/status", "Any", "ProductsController#status", "Application");
        });
    }

    @Test
    void mappingsOfTheApplicationComeBeforeTheOnesOfItsLibraries() {
        contextRunner.run(context -> {
            List<TableRow> rows = rows(context);

            assertThat(rows).extracting(row -> row.getCells().get(3).text()).contains("Application", "Library")
                    .isSortedAccordingTo(Comparator.naturalOrder());
            assertThat(rows).filteredOn(row -> row.getCells().get(3).text().equals("Application"))
                    .extracting(row -> row.getCells().get(0).text()).isSortedAccordingTo(String.CASE_INSENSITIVE_ORDER);
            assertThat(rows).filteredOn(row -> row.getCells().get(0).text().equals("/products/{id}"))
                    .extracting(row -> row.getCells().get(1).text()).containsExactly("PUT", "PATCH", "DELETE");
        });
    }

    @Test
    void methodIsABadgeThatStandsOutMoreTheMoreTheMethodChanges() {
        contextRunner.run(context -> {
            List<TableRow> rows = rows(context);

            assertThat(row(rows, "GET /products").getCells().get(1)).isEqualTo(TableCell.badge("GET", BadgeEmphasis.LOW));
            assertThat(row(rows, "POST /import").getCells().get(1)).isEqualTo(TableCell.badge("POST", BadgeEmphasis.MEDIUM));
            assertThat(row(rows, "PUT /products/{id}").getCells().get(1)).isEqualTo(TableCell.badge("PUT", BadgeEmphasis.HIGH));
            assertThat(row(rows, "DELETE /products/{id}").getCells().get(1)).isEqualTo(TableCell.badge("DELETE", BadgeEmphasis.HIGHEST));
            assertThat(row(rows, "Any /status").getCells().get(1)).isEqualTo(TableCell.badge("Any"));
        });
    }

    /**
     * A path is a link only when a browser can open it as written: a GET of a path without
     * variables, and without a header, a parameter, or a content type to consume that the
     * mapping requires. A browser accepts any content type, so one to produce is fine.
     */
    @Test
    void pathIsALinkWhenABrowserCanOpenIt() {
        contextRunner.run(context -> {
            List<TableRow> rows = rows(context);

            assertThat(row(rows, "GET /products").getCells().get(0)).isEqualTo(TableCell.link("/products", "/products"));
            assertThat(row(rows, "GET /reports").getCells().get(0)).isEqualTo(TableCell.text("/reports"));
            assertThat(row(rows, "GET /exports").getCells().get(0)).isEqualTo(TableCell.text("/exports"));
            assertThat(row(rows, "GET /prices").getCells().get(0)).isEqualTo(TableCell.link("/prices", "/prices"));
            assertThat(rows).filteredOn(row -> List.of("/products/{id}", "/status", "/import", "/webjars/**").contains(row.getCells().get(0).text()))
                    .extracting(row -> row.getCells().get(0)).allSatisfy(cell -> assertThat(cell).isInstanceOf(TableCell.Text.class));
        });
    }

    @Test
    void linkStartsFromThePathOfTheDispatcherServlet() {
        contextRunner
                .withPropertyValues("spring.mvc.servlet.path=/api")
                .run(context -> assertThat(row(rows(context), "GET /products").getCells().get(0))
                        .isEqualTo(TableCell.link("/products", "/api/products")));
    }

    @Test
    void conditionsOfAMappingAreInItsDetails() {
        contextRunner.run(context -> {
            List<TableRow> rows = rows(context);

            assertThat(row(rows, "PATCH /products/{id}").getDetails()).containsExactly(
                    InfoItem.code("Handler method", ProductsController.class.getCanonicalName() + "#change"),
                    InfoItem.code("Consumes", "application/json"),
                    InfoItem.code("Produces", "text/plain"),
                    InfoItem.code("Headers", "X-Shop=eu"),
                    InfoItem.code("Parameters", "!draft"));
            assertThat(row(rows, "GET /products").getDetails()).extracting(InfoItem::getLabel).containsExactly("Handler method");
        });
    }

    @Test
    void mappingsWithTheSameMethodAndPathAreToldApart() {
        contextRunner.run(context -> assertThat(rows(context)).filteredOn(row -> row.getCells().get(0).text().equals("/import"))
                .extracting(TableRow::getId).containsExactlyInAnyOrder("POST /import", "POST /import (2)"));
    }

    @Test
    void routesWrittenAsFunctionsAndPathsOfLibrariesAreListedToo() {
        contextRunner.run(context -> {
            List<TableRow> rows = rows(context);

            assertThat(rows).filteredOn(row -> row.getCells().get(2).text().equals("RequestMappingsPageTests.ShopConfiguration (function)"))
                    .singleElement().satisfies(row -> assertThat(texts(row))
                            .containsExactly("(GET && /greetings)", "", "RequestMappingsPageTests.ShopConfiguration (function)", "Application"));
            // The table shows the name of the static resource handler. The details show it in
            // full, once, including the locations of the resources.
            assertThat(rows).filteredOn(row -> row.getCells().get(0).text().equals("/webjars/**")).singleElement().satisfies(row -> {
                assertThat(texts(row)).containsExactly("/webjars/**", "", "ResourceHttpRequestHandler", "Library");
                assertThat(row.getDetails()).singleElement().satisfies(detail -> {
                    assertThat(detail.getLabel()).isEqualTo("Handler");
                    assertThat(detail.getValues()).singleElement().asString().startsWith("ResourceHttpRequestHandler [").contains("webjars");
                });
            });
        });
    }

    /**
     * The count next to the page on the card is computed without building the rows of the
     * page.
     */
    @Test
    void countIsTheNumberOfRows() {
        contextRunner.run(context -> assertThat(page(context).count()).isEqualTo(rows(context).size()));
    }

    private static RequestMappingsPage page(AssertableWebApplicationContext context) throws ServletException {
        // Spring Web MVC finds its handler mappings when the dispatcher servlet starts, which a
        // web server does in an application.
        DispatcherServlet dispatcherServlet = context.getBean(DispatcherServlet.class);
        if (dispatcherServlet.getHandlerMappings() == null) {
            dispatcherServlet.init(new MockServletConfig(context.getServletContext()));
        }
        return new RequestMappingsPage(context.getSourceApplicationContext(), context.getBeanProvider(DispatcherServletPath.class));
    }

    private static List<TableRow> rows(AssertableWebApplicationContext context) throws ServletException {
        return page(context).page().getRows().get();
    }

    private static TableRow row(List<TableRow> rows, String id) {
        return rows.stream().filter(row -> row.getId().equals(id)).findFirst().orElseThrow();
    }

    private static List<String> texts(TableRow row) {
        return row.getCells().stream().map(TableCell::text).toList();
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage
    @Import(ProductsController.class)
    static class ShopConfiguration {

        @Bean
        RouterFunction<ServerResponse> greetings() {
            return RouterFunctions.route().GET("/greetings", request -> ServerResponse.ok().body("Hello")).build();
        }

    }

    @RestController
    static class ProductsController {

        @GetMapping({ "/products", "/catalog" })
        String products() {
            return "products";
        }

        @RequestMapping(path = "/products/{id}", method = { RequestMethod.PUT, RequestMethod.PATCH }, consumes = "application/json",
                produces = "text/plain", headers = "X-Shop=eu", params = "!draft")
        String change(@PathVariable String id) {
            return id;
        }

        @DeleteMapping("/products/{id}")
        void remove(@PathVariable String id) {
        }

        @GetMapping(path = "/reports", params = "year")
        String reports() {
            return "reports";
        }

        @GetMapping(path = "/exports", consumes = "application/json")
        String exports() {
            return "exports";
        }

        @GetMapping(path = "/prices", produces = "application/json")
        String prices() {
            return "{}";
        }

        @RequestMapping("/status")
        String status() {
            return "open";
        }

        @PostMapping(path = "/import", consumes = "text/csv")
        String importCsv() {
            return "csv";
        }

        @PostMapping(path = "/import", consumes = "application/json")
        String importJson() {
            return "json";
        }

    }

}
