package io.arconia.dev.ui.modules.boot;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Contributes the Spring Boot module to the Dev UI.
 */
@AutoConfiguration
@ConditionalOnDevMode
@Incubating
public final class SpringBootDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule springBootDevUiModule(ConfigurableListableBeanFactory beanFactory) {
        BeansPage beans = new BeansPage(beanFactory);
        AutoConfigurationsPage autoConfigurations = new AutoConfigurationsPage(beanFactory);
        return DevUiModule.builder()
                .id("spring-boot")
                .title("Spring Boot")
                .description("Spring Boot takes an opinionated view of the Spring platform to build stand-alone, production-grade applications with minimal configuration.")
                .icon("leaf")
                .order(-100)
                .documentation("https://docs.spring.io/spring-boot/")
                .library("Spring Boot", SpringApplication.class)
                .library("Spring Framework", ApplicationContext.class)
                .page(beans.page(), beans::count)
                .page(autoConfigurations.page(), autoConfigurations::count)
                .build();
    }

}
