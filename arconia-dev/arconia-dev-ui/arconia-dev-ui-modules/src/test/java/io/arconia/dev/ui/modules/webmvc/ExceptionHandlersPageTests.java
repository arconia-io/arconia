package io.arconia.dev.ui.modules.webmvc;

import java.time.temporal.UnsupportedTemporalTypeException;
import java.util.List;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link ExceptionHandlersPage}.
 */
class ExceptionHandlersPageTests {

    private static final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DispatcherServletAutoConfiguration.class, WebMvcAutoConfiguration.class))
            .withUserConfiguration(ShopConfiguration.class);

    @Test
    void handlersAreListedByTheExceptionTheyHandle() {
        contextRunner.run(context -> assertThat(rows(context)).extracting(ExceptionHandlersPageTests::texts).containsExactly(
                List.of("IllegalArgumentException", "ExceptionHandlersPageTests.ShopAdvice#invalid", "Every controller", "Application"),
                List.of("IllegalStateException", "ExceptionHandlersPageTests.ShopAdvice#conflict", "Every controller", "Application"),
                List.of("NoSuchElementException", "ExceptionHandlersPageTests.ProductsController#missing", "Its controller", "Application"),
                List.of("UnsupportedOperationException", "ExceptionHandlersPageTests.ProductsAdvice#unsupported", "Some controllers", "Application"),
                List.of("UnsupportedTemporalTypeException", "ExceptionHandlersPageTests.ProductsAdvice#unsupported", "Some controllers",
                        "Application")));
    }

    @Test
    void handlerShowsWhatItAnswersWithInItsDetails() {
        contextRunner.run(context -> assertThat(row(rows(context), ShopAdvice.class.getName() + "#invalid " + IllegalArgumentException.class.getName())
                .getDetails()).containsExactly(
                        InfoItem.code("Exception", IllegalArgumentException.class.getName()),
                        InfoItem.code("Handler method", ShopAdvice.class.getName() + "#invalid"),
                        InfoItem.of("Response status", "400 Bad Request"),
                        InfoItem.code("Produces", "text/plain")));
    }

    @Test
    void handlerOfAnAdviceShowsTheControllersTheAdviceSelects() {
        contextRunner.run(context -> {
            String unsupported = ProductsAdvice.class.getName() + "#unsupported " + UnsupportedOperationException.class.getName();

            assertThat(row(rows(context), unsupported).getDetails()).contains(InfoItem.code("Controllers of type", ProductsController.class.getName()));
        });
    }

    @Test
    void countIsTheNumberOfRows() {
        contextRunner.run(context -> assertThat(new ExceptionHandlersPage(context.getSourceApplicationContext()).count())
                .isEqualTo(rows(context).size()));
    }

    private static List<TableRow> rows(AssertableWebApplicationContext context) {
        return new ExceptionHandlersPage(context.getSourceApplicationContext()).page().getRows().get();
    }

    private static TableRow row(List<TableRow> rows, String id) {
        return rows.stream().filter(row -> row.getId().equals(id)).findFirst().orElseThrow();
    }

    private static List<String> texts(TableRow row) {
        return row.getCells().stream().map(TableCell::text).toList();
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage
    @Import({ ProductsController.class, ShopAdvice.class, ProductsAdvice.class })
    static class ShopConfiguration {

    }

    @RestControllerAdvice
    static class ShopAdvice {

        @ExceptionHandler(value = IllegalArgumentException.class, produces = "text/plain")
        @ResponseStatus(HttpStatus.BAD_REQUEST)
        String invalid() {
            return "invalid";
        }

        @ExceptionHandler
        String conflict(IllegalStateException exception) {
            return "conflict";
        }

    }

    @RestControllerAdvice(assignableTypes = ProductsController.class)
    static class ProductsAdvice {

        @ExceptionHandler({ UnsupportedOperationException.class, UnsupportedTemporalTypeException.class })
        String unsupported() {
            return "unsupported";
        }

    }

    @RestController
    static class ProductsController {

        @ExceptionHandler(NoSuchElementException.class)
        String missing() {
            return "missing";
        }

        @GetMapping("/products")
        String products() {
            return "products";
        }

    }

}
