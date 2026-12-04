package io.arconia.dev.services.artemis;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.amqp.autoconfigure.AmqpConnectionDetails;
import org.springframework.boot.artemis.autoconfigure.ArtemisConnectionDetails;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.boot.artemis.autoconfigure.ArtemisMode;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.activemq.ArtemisContainer;
import org.testcontainers.containers.GenericContainer;

import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;
import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link ArtemisDevServicesAutoConfiguration}.
 */
class ArtemisDevServicesAutoConfigurationTests extends BaseDevServicesAutoConfigurationTests {

    ArtemisDevServicesAutoConfigurationTests() {
        super(ArtemisDevServicesAutoConfiguration.class, "artemis", ArtemisContainer.class, ArtemisConnectionDetails.class);
    }

    @Override
    protected GenericContainer<?> createDiscoverableContainer(String ownerId) {
        var properties = new ArtemisDevServicesProperties();
        return asDiscoverableContainer(ArtemisDevServicesAutoConfiguration.createContainer(properties), properties, ownerId);
    }

    @Override
    protected Map<String, Integer> additionalFixedPortProperties() {
        return Map.of("management-console-port", ArtemisDevServicesAutoConfiguration.WEB_CONSOLE_PORT);
    }

    @Override
    protected void assertDiscoveredConnectionDetails(AssertableApplicationContext context, GenericContainer<?> discoveredContainer) {
        ArtemisContainer container = (ArtemisContainer) discoveredContainer;
        ArtemisConnectionDetails connectionDetails = context.getBean(ArtemisConnectionDetails.class);
        assertThat(connectionDetails.getMode()).isEqualTo(ArtemisMode.NATIVE);
        assertThat(connectionDetails.getBrokerUrl()).isEqualTo(container.getBrokerUrl());
        assertThat(connectionDetails.getUser()).isEqualTo(container.getUser());
        assertThat(connectionDetails.getPassword()).isEqualTo(container.getPassword());

        // An AMQP 1.0 client connects to the AMQP listener of the discovered container.
        AmqpConnectionDetails amqp = context.getBean(AmqpConnectionDetails.class);
        assertThat(amqp.getAddress()).isEqualTo(new AmqpConnectionDetails.Address(container.getHost(),
                container.getMappedPort(ArtemisDevServicesAutoConfiguration.AMQP_PORT)));
        assertThat(amqp.getUsername()).isEqualTo(container.getUser());
        assertThat(amqp.getPassword()).isEqualTo(container.getPassword());
    }

    @Test
    void connectionDetailsAvailableForEveryClient() {
        getContextRunner()
                .withConfiguration(AutoConfigurations.of(ServiceConnectionAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=test")
                .run(context -> {
                    assertThat(context).hasSingleBean(ArtemisConnectionDetails.class);
                    assertThat(context).hasSingleBean(AmqpConnectionDetails.class);
                });
    }

    @Test
    void credentialsApplied() {
        getContextRunner()
                .withPropertyValues(
                        "arconia.dev.services.%s.username=myusername".formatted(getServiceName()),
                        "arconia.dev.services.%s.password=mypassword".formatted(getServiceName()))
                .run(context -> {
                    var container = (ArtemisContainer) context.getBean(getContainerClass());
                    // ArtemisContainer applies the credentials to its environment when configured, right before starting.
                    ReflectionTestUtils.invokeMethod(container, "configure");
                    assertThat(container.getUser()).isEqualTo("myusername");
                    assertThat(container.getPassword()).isEqualTo("mypassword");
                });
    }

    @Test
    @DisabledIfDockerUnavailable
    void devServiceLinksExposeTheManagementConsole() {
        contextRunnerWithContainerLifecycle().run(context -> {
            var container = context.getBean(getContainerClass());
            List<DevServiceLink> links = context.getBean(DevServiceRegistration.class).getLinks();
            assertThat(links).extracting(DevServiceLink::label).containsExactly("Artemis Management Console");
            assertThat(links).extracting(DevServiceLink::url).containsExactly(
                    "http://" + container.getHost() + ":" + container.getMappedPort(ArtemisDevServicesAutoConfiguration.WEB_CONSOLE_PORT) + "/console");
        });
    }

}
