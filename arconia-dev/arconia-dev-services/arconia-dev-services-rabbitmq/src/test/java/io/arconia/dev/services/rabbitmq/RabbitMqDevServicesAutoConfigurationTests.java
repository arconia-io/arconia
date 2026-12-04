package io.arconia.dev.services.rabbitmq;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitConnectionDetails;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;
import io.arconia.dev.services.tests.DevServiceContainers;
import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;
import io.arconia.dev.services.tests.SslTestCertificates;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link RabbitMqDevServicesAutoConfiguration}.
 */
class RabbitMqDevServicesAutoConfigurationTests extends BaseDevServicesAutoConfigurationTests {

    RabbitMqDevServicesAutoConfigurationTests() {
        super(RabbitMqDevServicesAutoConfiguration.class, "rabbitmq", RabbitMQContainer.class, RabbitConnectionDetails.class);
    }

    @Override
    protected GenericContainer<?> createDiscoverableContainer(String ownerId) {
        var properties = new RabbitMqDevServicesProperties();
        return asDiscoverableContainer(RabbitMqDevServicesAutoConfiguration.createContainer(properties), properties, ownerId);
    }

    @Override
    protected Map<String, Integer> additionalFixedPortProperties() {
        return Map.of("management-console-port", RabbitMqDevServicesAutoConfiguration.HTTP_PORT);
    }

    @Override
    protected void assertDiscoveredConnectionDetails(AssertableApplicationContext context, GenericContainer<?> discoveredContainer) {
        RabbitMQContainer container = (RabbitMQContainer) discoveredContainer;
        RabbitConnectionDetails connectionDetails = context.getBean(RabbitConnectionDetails.class);
        assertThat("amqp://%s:%d".formatted(connectionDetails.getFirstAddress().host(), connectionDetails.getFirstAddress().port()))
                .isEqualTo(container.getAmqpUrl());
        assertThat(connectionDetails.getUsername()).isEqualTo(container.getAdminUsername());
        assertThat(connectionDetails.getPassword()).isEqualTo(container.getAdminPassword());
    }

    @Test
    void credentialsApplied() {
        getContextRunner()
                .withPropertyValues(
                        "arconia.dev.services.%s.username=myusername".formatted(getServiceName()),
                        "arconia.dev.services.%s.password=mypassword".formatted(getServiceName()))
                .run(context -> {
                    var container = (RabbitMQContainer) context.getBean(getContainerClass());
                    assertThat(container.getAdminUsername()).isEqualTo("myusername");
                    assertThat(container.getAdminPassword()).isEqualTo("mypassword");
                });
    }

    @Test
    void sslApplied() {
        getContextRunner()
                .withPropertyValues(SslTestCertificates.pemProperties(getServiceName()))
                .run(context -> {
                    var container = (RabbitMQContainer) context.getBean(getContainerClass());
                    assertThat(DevServiceContainers.copiedFiles(container)).containsValues(
                            RabbitMqDevServicesAutoConfiguration.SSL_DIRECTORY + "server.crt",
                            RabbitMqDevServicesAutoConfiguration.SSL_DIRECTORY + "server.key",
                            RabbitMqDevServicesAutoConfiguration.SSL_DIRECTORY + "ca.crt",
                            RabbitMqDevServicesAutoConfiguration.SSL_CONFIGURATION_FILE);
                });
    }

    @Test
    void fixedPortBindsTheAmqpsListenerWhenSslIsEnabled() {
        getContextRunner()
                .withPropertyValues(SslTestCertificates.pemProperties(getServiceName()))
                .withPropertyValues("arconia.dev.services.%s.port=1234".formatted(getServiceName()))
                .run(context -> {
                    var container = (RabbitMQContainer) context.getBean(getContainerClass());
                    assertThat(container.getPortBindings()).contains("1234:" + RabbitMqDevServicesAutoConfiguration.AMQPS_PORT + "/tcp");
                });
    }

    @Test
    @DisabledIfDockerUnavailable
    void devServiceLinksExposeTheManagementConsole() {
        contextRunnerWithContainerLifecycle().run(context -> {
            var container = context.getBean(getContainerClass());
            List<DevServiceLink> links = context.getBean(DevServiceRegistration.class).getLinks();
            assertThat(links).extracting(DevServiceLink::label).containsExactly("RabbitMQ Management Console");
            assertThat(links).extracting(DevServiceLink::url).containsExactly(
                    "http://" + container.getHost() + ":" + container.getMappedPort(RabbitMqDevServicesAutoConfiguration.HTTP_PORT));
        });
    }

}
