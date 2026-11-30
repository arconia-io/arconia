package io.arconia.dev.ui.modules.health;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.health.autoconfigure.contributor.HealthContributorAutoConfiguration;
import org.springframework.boot.health.autoconfigure.registry.HealthContributorRegistryAutoConfiguration;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.ReactiveHealthIndicator;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.CardsPage;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link HealthDevUiModuleAutoConfiguration}.
 */
class HealthDevUiModuleAutoConfigurationTests {

    private static final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(HealthContributorAutoConfiguration.class,
                    HealthContributorRegistryAutoConfiguration.class, HealthDevUiModuleAutoConfiguration.class));

    @Test
    void moduleIsContributedInDevModeWithTheHealthOfTheApplication() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withBean("shopApiHealthIndicator", HealthIndicator.class, () -> () -> Health.down().build())
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("health");
                    assertThat(module.getTitle()).isEqualTo("Health");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("management.health");
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Spring Boot");
                    assertThat(module.getStatus().get()).isEqualTo(Status.error("Down"));
                    assertThat(module.getItems().get()).extracting(CardItem::getLabel).containsExactly("Health checks", "Not working");
                    assertThat(module.getPages()).singleElement().satisfies(page -> {
                        assertThat(page.page().getId()).isEqualTo("components");
                        assertThat(page.count().get()).isEqualTo(2);
                        assertThat(((TablePage) page.page()).getRows().get()).extracting(TableRow::getId).containsExactly("shopApi", "ping");
                    });
                    assertThat(context).doesNotHaveBean(CardsPage.class);
                });
    }

    /**
     * Spring Boot registers the health checks written with Reactor separately from the others,
     * and the Redis health check is one of them in any application that connects with Lettuce.
     * They still count for the health of the application, as they do for its health endpoint.
     */
    @Test
    void healthChecksThatSpringBootKeepsApartAreToldToo() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withBean("redisHealthIndicator", ReactiveHealthIndicator.class, () -> () -> Mono.just(Health.outOfService().build()))
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getStatus().get()).isEqualTo(Status.warning("Out of service"));
                    assertThat(module.getPages()).singleElement().satisfies(page -> {
                        assertThat(page.count().get()).isEqualTo(2);
                        assertThat(((TablePage) page.page()).getRows().get()).extracting(TableRow::getId).containsExactly("redis", "ping");
                    });
                });
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedWithoutTheHealthSupportOfSpringBoot() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(HealthDevUiModuleAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

}
