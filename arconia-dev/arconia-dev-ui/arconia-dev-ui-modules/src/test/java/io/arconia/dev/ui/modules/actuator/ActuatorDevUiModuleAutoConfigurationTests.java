package io.arconia.dev.ui.modules.actuator;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.autoconfigure.beans.BeansEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.endpoint.EndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.endpoint.web.WebEndpointAutoConfiguration;
import org.springframework.boot.actuate.autoconfigure.logging.LoggersEndpointAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link ActuatorDevUiModuleAutoConfiguration}.
 */
class ActuatorDevUiModuleAutoConfigurationTests {

    private static final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(EndpointAutoConfiguration.class, WebEndpointAutoConfiguration.class,
                    BeansEndpointAutoConfiguration.class, LoggersEndpointAutoConfiguration.class,
                    ActuatorDevUiModuleAutoConfiguration.class))
            .withBean(LoggingSystem.class, () -> LoggingSystem.get(ActuatorDevUiModuleAutoConfigurationTests.class.getClassLoader()))
            .withPropertyValues("management.endpoints.web.exposure.include=beans,loggers");

    @Test
    void moduleIsContributedInDevModeToAnApplicationWithActuator() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("actuator");
                    assertThat(module.getTitle()).isEqualTo("Actuator");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("management.endpoints");
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Spring Boot");
                    assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("endpoints");
                    assertThat(module.getPages().getFirst().count().get()).isEqualTo(2);
                    assertThat(module.getItems().get()).containsExactly(InfoItem.code("Base path", "/actuator"));
                });
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedToAnApplicationWithoutActuatorEndpoints() {
        new WebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(ActuatorDevUiModuleAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    /**
     * An endpoint that answers a GET request at its own path can be opened from the page.
     */
    @Test
    void endpointsAreListedWithALinkToOpenThem() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    List<TableRow> rows = rows(context.getBean(DevUiModule.class));

                    assertThat(rows).extracting(row -> texts(row)).containsExactly(
                            List.of("beans", "/actuator/beans", "GET"),
                            List.of("loggers", "/actuator/loggers", "GET, POST"));
                    assertThat(rows.getFirst().getCells().get(1)).isEqualTo(TableCell.link("/actuator/beans", "/actuator/beans"));
                    assertThat(rows.getLast().getDetails()).containsExactly(InfoItem.code("Operations",
                            List.of("GET /actuator/loggers", "GET /actuator/loggers/{name}", "POST /actuator/loggers/{name}")));
                });
    }

    @Test
    void endpointsFollowTheBasePathOfTheApplication() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("management.endpoints.web.base-path=/manage")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);

                    assertThat(module.getItems().get()).containsExactly(InfoItem.code("Base path", "/manage"));
                    assertThat(rows(module)).extracting(row -> texts(row).get(1)).containsExactly("/manage/beans", "/manage/loggers");
                });
    }

    /**
     * With a server of their own, the endpoints are at another address than the application.
     */
    @Test
    void endpointsOnAServerOfTheirOwnAreLinkedAtItsAddress() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("local.server.port=8080", "local.management.port=9090")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);

                    assertThat(module.getItems().get()).containsExactly(InfoItem.code("Base path", "/actuator"),
                            InfoItem.of("Management port", "9090"));
                    assertThat(rows(module).getFirst().getCells().get(1))
                            .isEqualTo(TableCell.link("http://localhost:9090/actuator/beans", "http://localhost:9090/actuator/beans"));
                });
    }

    private static List<TableRow> rows(DevUiModule module) {
        return ((TablePage) module.getPages().getFirst().page()).getRows().get();
    }

    private static List<String> texts(TableRow row) {
        return row.getCells().stream().map(TableCell::text).toList();
    }

}
