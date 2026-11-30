package io.arconia.dev.ui.server.autoconfigure;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationPredicate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.actuate.endpoint.SanitizingFunction;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.Ordered;
import org.springframework.http.server.observation.ServerRequestObservationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletConfig;
import org.springframework.mock.web.MockServletContext;

import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;


import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiAutoConfiguration}.
 */
class DevUiAutoConfigurationTests {

    private static final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DevUiAutoConfiguration.class));

    @Test
    void devUiIsAvailableWhenDevModeIsEnabled() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    assertThat(context).hasBean("devUiServlet");
                    assertThat(context).hasBean("devUiFilter");
                    assertThat(context).hasBean("devUiPropertiesPage");
                    assertThat(context).hasBean("devUiEnvironmentPage");
                });
    }

    @Test
    void loggersPageIsAvailableWhenTheApplicationHasALoggingSystem() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withBean(LoggingSystem.class, () -> LoggingSystem.get(getClass().getClassLoader()))
                .run(context -> assertThat(context.getBean("devUiLoggersPage", TablePage.class).getRows().get())
                        .extracting(TableRow::getId).contains("ROOT"));
    }

    @Test
    void dependenciesPageIsAvailableWhenTheApplicationHasAnSbom() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new URLClassLoader(new URL[] { getClass().getResource("/sbom/") }, getClass().getClassLoader()))
                .run(context -> assertThat(context.getBean("devUiDependenciesPage", TablePage.class).getRows().get())
                        .extracting(row -> row.getCells().getFirst().text()).contains("spring-core"));
    }

    @Test
    void dependenciesPageIsNotAvailableWithoutAnSbom() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean("devUiDependenciesPage"));
    }

    @Test
    void loggersPageIsNotAvailableWithoutALoggingSystem() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean("devUiLoggersPage"));
    }

    @Test
    void devUiIsNotAvailableWhenTestModeIsEnabled() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=test")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiAutoConfiguration.class));
    }

    @Test
    void devUiIsNotAvailableWhenProdModeIsEnabled() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiAutoConfiguration.class));
    }

    @Test
    void devUiIsNotAvailableWhenDisabled() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("arconia.dev.ui.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiAutoConfiguration.class));
    }

    @Test
    void devUiIsNotAvailableWhenNotWebApplication() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DevUiAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiAutoConfiguration.class));
    }

    @Test
    void addressIsTheOneOfTheDevUiOnTheLocalMachine() {
        assertThat(DevUiAutoConfiguration.address(false, 8080, "")).isEqualTo("http://localhost:8080/a/dev");
        assertThat(DevUiAutoConfiguration.address(false, 9000, "/shop")).isEqualTo("http://localhost:9000/shop/a/dev");
        assertThat(DevUiAutoConfiguration.address(true, 8443, "")).isEqualTo("https://localhost:8443/a/dev");
    }

    @Test
    void servletIsMappedToTheDevUiPath() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    ServletRegistrationBean<?> registration = context.getBean("devUiServlet", ServletRegistrationBean.class);
                    assertThat(registration.getUrlMappings()).containsExactly("/a/dev/*");
                    assertThat(registration).extracting("loadOnStartup").isEqualTo(1);
                });
    }

    @Test
    void pagesAreLookedUpWhenTheServletIsInitializedAndNotWhenItIsCreated() {
        LazyPageConfiguration.created.set(0);
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withUserConfiguration(LazyPageConfiguration.class)
                .run(context -> {
                    ServletRegistrationBean<?> registration = context.getBean("devUiServlet", ServletRegistrationBean.class);
                    assertThat(LazyPageConfiguration.created).hasValue(0);

                    registration.getServlet().init(new MockServletConfig(new MockServletContext()));

                    assertThat(LazyPageConfiguration.created).hasValue(1);
                });
    }

    @Test
    void filterCoversTheDevUiPathAheadOfTheOtherFilters() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    FilterRegistrationBean<?> registration = context.getBean("devUiFilter", FilterRegistrationBean.class);
                    assertThat(registration.getUrlPatterns()).containsExactly("/a/dev/*");
                    assertThat(registration.getOrder()).isEqualTo(Ordered.HIGHEST_PRECEDENCE + 10);
                });
    }

    @ParameterizedTest
    @CsvSource(textBlock = """
            '',     /a/dev,                    false
            '',     /a/dev/,                   false
            '',     /a/dev/api/pages,          false
            /app,   /app/a/dev/static/app.js,  false
            '',     /a/dev-of-the-application, true
            '',     /books,                    true
            /app,   /app/books,                true
            /app,   /,                         true
            """)
    void requestsToTheDevUiAreNotObserved(String contextPath, String uri, boolean observed) {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
                    request.setContextPath(contextPath);
                    var observationContext = new ServerRequestObservationContext(request, new MockHttpServletResponse());

                    assertThat(context.getBean(ObservationPredicate.class).test("http.server.requests", observationContext))
                            .isEqualTo(observed);
                });
    }

    @Test
    void otherObservationsAreNotAffected() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context.getBean(ObservationPredicate.class).test("books.find", new Observation.Context()))
                        .isTrue());
    }

    @Test
    void requestsToTheDevUiAreObservedWhenEnabled() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("arconia.dev.ui.observations.enabled=true")
                .run(context -> assertThat(context).doesNotHaveBean(ObservationPredicate.class));
    }

    @Test
    void sanitizingFunctionsOfTheApplicationHideValuesOnTheEnvironmentPage() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("app.customer-number=12345")
                .withBean(SanitizingFunction.class, () -> SanitizingFunction.sanitizeValue().ifKeyEquals("app.customer-number"))
                .run(context -> assertThat(context.getBean("devUiEnvironmentPage", TablePage.class).getRows().get())
                        .filteredOn(row -> row.getCells().getFirst().text().equals("app.customer-number"))
                        .singleElement()
                        .satisfies(row -> assertThat(row.getCells().get(1)).isEqualTo(TableCell.secret("12345"))));
    }

    @Configuration(proxyBeanMethods = false)
    static class LazyPageConfiguration {

        static final AtomicInteger created = new AtomicInteger();

        @Bean
        @Lazy
        TablePage lazyPage() {
            created.incrementAndGet();
            return TablePage.builder().id("lazy").title("Lazy").columns("Name").rows(List::of).build();
        }

    }

}
