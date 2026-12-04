package io.arconia.dev.services.core.registration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.service.connection.ConnectionDetails;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

import io.arconia.dev.services.core.TestDevServicesProperties;
import io.arconia.dev.services.core.registration.DevServiceContainerConnectionDetailsFactory.DevServiceContainerConnectionDetails;
import io.arconia.dev.services.core.registration.DevServicesTestSupport.TestLinkContainer;
import io.arconia.dev.services.core.registration.DevServicesTestSupport.TestPostgresContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevServiceContainerConnectionDetailsFactory}.
 */
class DevServiceContainerConnectionDetailsFactoryTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ServiceConnectionAutoConfiguration.class));

    @Test
    void whenNoOtherFactoryProvidesConnectionDetailsThenDevServiceStillStarts() {
        contextRunner
                .withUserConfiguration(DevServiceConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(TestPostgresContainer.class);
                    assertThat(context.getBeansOfType(ConnectionDetails.class).values())
                            .singleElement().isInstanceOf(DevServiceContainerConnectionDetails.class);
                });
    }

    @Test
    void whenSeveralDevServicesThenEachStarts() {
        contextRunner
                .withUserConfiguration(SeveralDevServicesConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(TestPostgresContainer.class);
                    assertThat(context).hasSingleBean(TestLinkContainer.class);
                });
    }

    @Test
    void whenContainerIsDeclaredByTheApplicationThenNoConnectionDetailsAreProvidedForIt() {
        contextRunner
                .withUserConfiguration(ApplicationContainerConfiguration.class)
                .run(context -> {
                    // Spring Boot keeps reporting a service connection nothing connects to.
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasMessageContaining("No ConnectionDetails found for source");
                });
    }

    @Configuration(proxyBeanMethods = false)
    @Import(DevServiceRegistrar.class)
    static class DevServiceConfiguration {}

    @Configuration(proxyBeanMethods = false)
    @Import({DevServiceRegistrar.class, OtherDevServiceRegistrar.class})
    static class SeveralDevServicesConfiguration {}

    @Configuration(proxyBeanMethods = false)
    static class ApplicationContainerConfiguration {

        @Bean
        @ServiceConnection
        TestPostgresContainer applicationContainer() {
            return new TestPostgresContainer();
        }

    }

    static class DevServiceRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            DevServicesTestSupport.registerPostgresDevService(registry);
        }

    }

    static class OtherDevServiceRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            registry.registerDevService(service -> service
                    .name("linky")
                    .title("Test Dev Service")
                    .properties(TestDevServicesProperties.DEFAULT)
                    .container(TestLinkContainer.class, TestLinkContainer::new));
        }

    }

}
