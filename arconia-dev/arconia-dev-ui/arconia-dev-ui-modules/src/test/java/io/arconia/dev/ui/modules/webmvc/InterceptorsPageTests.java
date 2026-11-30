package io.arconia.dev.ui.modules.webmvc;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationPackage;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.assertj.AssertableWebApplicationContext;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.ui.ModelMap;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.context.request.WebRequestInterceptor;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link InterceptorsPage}.
 */
class InterceptorsPageTests {

    private static final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DispatcherServletAutoConfiguration.class, WebMvcAutoConfiguration.class))
            .withUserConfiguration(ShopConfiguration.class);

    @Test
    void interceptorsAreListedInTheOrderARequestGoesThroughThem() {
        contextRunner.run(context -> {
            List<TableRow> rows = rows(context);

            assertThat(rows).extracting(row -> row.getCells().get(1).text())
                    .containsSubsequence("InterceptorsPageTests.TenantInterceptor", "InterceptorsPageTests.AuditInterceptor");
            for (int index = 0; index < rows.size(); index++) {
                assertThat(rows.get(index).getCells().getFirst()).isEqualTo(TableCell.badge(String.valueOf(index + 1)));
            }
        });
    }

    @Test
    void interceptorShowsThePathsItAppliesTo() {
        contextRunner.run(context -> {
            List<TableRow> rows = rows(context);

            TableRow tenant = row(rows, TenantInterceptor.class);
            assertThat(texts(tenant)).endsWith("InterceptorsPageTests.TenantInterceptor", "/products/**", "Application");
            assertThat(tenant.getDetails()).containsExactly(
                    InfoItem.code("Class", TenantInterceptor.class.getName()),
                    InfoItem.code("Excluded path patterns", "/products/public/**"));
            TableRow audit = row(rows, AuditInterceptor.class);
            assertThat(texts(audit)).endsWith("InterceptorsPageTests.AuditInterceptor", "All paths", "Application");
            assertThat(audit.getDetails()).containsExactly(InfoItem.code("Class", AuditInterceptor.class.getName()));
        });
    }

    /**
     * Spring Web MVC wraps a web request interceptor in an adapter, which is the same for all of
     * them, so the interceptor is shown under its own class.
     */
    @Test
    void webRequestInterceptorIsShownUnderItsOwnClass() {
        contextRunner.run(context -> assertThat(rows(context)).extracting(row -> row.getCells().get(1).text())
                .contains("InterceptorsPageTests.LocaleRequestInterceptor")
                .doesNotContain("WebRequestHandlerInterceptorAdapter"));
    }

    @Test
    void interceptorsOfSpringBootAreDefinedByALibrary() {
        contextRunner.run(context -> assertThat(rows(context)).extracting(row -> row.getCells().get(3).text()).contains("Library"));
    }

    @Test
    void countIsTheNumberOfRows() {
        contextRunner.run(context -> assertThat(new InterceptorsPage(context.getSourceApplicationContext()).count())
                .isEqualTo(rows(context).size()));
    }

    private static List<TableRow> rows(AssertableWebApplicationContext context) {
        return new InterceptorsPage(context.getSourceApplicationContext()).page().getRows().get();
    }

    private static TableRow row(List<TableRow> rows, Class<?> type) {
        return rows.stream().filter(row -> row.getId().endsWith(" " + type.getName())).findFirst().orElseThrow();
    }

    private static List<String> texts(TableRow row) {
        return row.getCells().stream().map(TableCell::text).toList();
    }

    @Configuration(proxyBeanMethods = false)
    @AutoConfigurationPackage
    static class ShopConfiguration {

        @Bean
        WebMvcConfigurer shopInterceptors() {
            return new WebMvcConfigurer() {

                @Override
                public void addInterceptors(InterceptorRegistry registry) {
                    registry.addInterceptor(new TenantInterceptor()).addPathPatterns("/products/**").excludePathPatterns("/products/public/**");
                    registry.addInterceptor(new AuditInterceptor());
                    registry.addWebRequestInterceptor(new LocaleRequestInterceptor());
                }

            };
        }

    }

    static class TenantInterceptor implements HandlerInterceptor {

    }

    static class AuditInterceptor implements HandlerInterceptor {

    }

    static class LocaleRequestInterceptor implements WebRequestInterceptor {

        @Override
        public void preHandle(WebRequest request) {
        }

        @Override
        public void postHandle(WebRequest request, @Nullable ModelMap model) {
        }

        @Override
        public void afterCompletion(WebRequest request, @Nullable Exception ex) {
        }

    }

}
