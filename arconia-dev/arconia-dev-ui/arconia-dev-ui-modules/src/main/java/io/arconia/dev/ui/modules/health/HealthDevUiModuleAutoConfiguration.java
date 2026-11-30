package io.arconia.dev.ui.modules.health;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.health.actuate.endpoint.StatusAggregator;
import org.springframework.boot.health.contributor.HealthContributors;
import org.springframework.boot.health.registry.HealthContributorRegistry;
import org.springframework.boot.health.registry.ReactiveHealthContributorRegistry;
import org.springframework.context.annotation.Bean;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Contributes the Health module to the Dev UI.
 */
@AutoConfiguration(afterName = { "org.springframework.boot.health.autoconfigure.registry.HealthContributorRegistryAutoConfiguration",
        "org.springframework.boot.health.autoconfigure.actuate.endpoint.HealthEndpointAutoConfiguration" })
@ConditionalOnDevMode
@ConditionalOnClass(HealthContributorRegistry.class)
@ConditionalOnBean(HealthContributorRegistry.class)
@Incubating
public final class HealthDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule healthDevUiModule(HealthContributorRegistry healthContributorRegistry,
            ObjectProvider<ReactiveHealthContributorRegistry> reactiveHealthContributorRegistry, ObjectProvider<StatusAggregator> statusAggregator) {
        ReactiveHealthContributorRegistry reactiveRegistry = reactiveHealthContributorRegistry.getIfUnique();
        HealthContributors contributors = (reactiveRegistry != null)
                ? HealthContributors.of(healthContributorRegistry, reactiveRegistry.asHealthContributors()) : healthContributorRegistry;
        HealthComponents components = new HealthComponents(contributors);
        // The application can define how statuses are aggregated, and the health endpoint
        // follows that too.
        HealthSummary summary = new HealthSummary(components, statusAggregator.getIfUnique(StatusAggregator::getDefault));
        return DevUiModule.builder()
                .id("health")
                .title("Health")
                .description("Spring Boot health support reports the status of a running application and of the components it depends on.")
                .icon("heart-pulse")
                .documentation("https://docs.spring.io/spring-boot/reference/actuator/endpoints.html#actuator.endpoints.health")
                .propertiesPrefix("management.health")
                .library("Spring Boot", HealthContributorRegistry.class)
                .status(summary::status)
                .items(summary::items)
                .page(components.page(), components::count)
                .build();
    }

}
