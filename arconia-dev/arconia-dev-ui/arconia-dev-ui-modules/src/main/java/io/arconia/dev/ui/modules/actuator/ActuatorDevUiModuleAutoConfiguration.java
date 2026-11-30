package io.arconia.dev.ui.modules.actuator;

import org.springframework.boot.actuate.endpoint.web.PathMappedEndpoints;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Contributes the Actuator module to the Dev UI.
 */
@AutoConfiguration(afterName = "org.springframework.boot.actuate.autoconfigure.endpoint.web.WebEndpointAutoConfiguration")
@ConditionalOnDevMode
@ConditionalOnClass(PathMappedEndpoints.class)
@ConditionalOnBean(PathMappedEndpoints.class)
@Incubating
public final class ActuatorDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule actuatorDevUiModule(ApplicationContext applicationContext) {
        ActuatorEndpoints endpoints = new ActuatorEndpoints(applicationContext);
        return DevUiModule.builder()
                .id("actuator")
                .title("Actuator")
                .description("Spring Boot Actuator provides endpoints to monitor and manage a running application.")
                .icon("gauge")
                .documentation("https://docs.spring.io/spring-boot/reference/actuator/endpoints.html")
                .propertiesPrefix("management.endpoints")
                .library("Spring Boot", PathMappedEndpoints.class)
                .items(endpoints::items)
                .page(endpoints.page(), endpoints::count)
                .build();
    }

}
