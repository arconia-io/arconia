package io.arconia.dev.services.rabbitmq;

import java.net.URI;
import java.util.List;
import java.util.Map;

import com.rabbitmq.client.ConnectionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.amqp.autoconfigure.AmqpConnectionDetails;
import org.springframework.boot.amqp.rabbitmq.autoconfigure.AmqpRabbitConnectionDetails;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitConnectionDetails;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;
import io.arconia.dev.services.tests.DevServiceContainers;
import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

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

        // The AMQP 1.0 clients connect to the same listener of the discovered container.
        URI amqpUri = URI.create(container.getAmqpUrl());
        AmqpRabbitConnectionDetails amqpRabbit = context.getBean(AmqpRabbitConnectionDetails.class);
        assertThat(amqpRabbit.getAddress()).isEqualTo(new AmqpRabbitConnectionDetails.Address(amqpUri.getHost(), amqpUri.getPort()));
        assertThat(amqpRabbit.getUsername()).isEqualTo(container.getAdminUsername());
        assertThat(amqpRabbit.getPassword()).isEqualTo(container.getAdminPassword());
        AmqpConnectionDetails amqp = context.getBean(AmqpConnectionDetails.class);
        assertThat(amqp.getAddress()).isEqualTo(new AmqpConnectionDetails.Address(amqpUri.getHost(), amqpUri.getPort()));
        assertThat(amqp.getUsername()).isEqualTo(container.getAdminUsername());
        assertThat(amqp.getPassword()).isEqualTo(container.getAdminPassword());
    }

    @Test
    void connectionDetailsAvailableForEveryClient() {
        getContextRunner()
                .withConfiguration(AutoConfigurations.of(ServiceConnectionAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=test")
                .run(context -> {
                    assertThat(context).hasSingleBean(RabbitConnectionDetails.class);
                    assertThat(context).hasSingleBean(AmqpRabbitConnectionDetails.class);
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
                    var container = (RabbitMQContainer) context.getBean(getContainerClass());
                    assertThat(container.getAdminUsername()).isEqualTo("myusername");
                    assertThat(container.getAdminPassword()).isEqualTo("mypassword");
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

    @Test
    @DisabledIfDockerUnavailable
    void virtualHostsCreated() {
        contextRunnerWithContainerLifecycle()
                .withPropertyValues("arconia.dev.services.%s.virtual-hosts=orders,billing".formatted(getServiceName()))
                .run(context -> {
                    var container = (RabbitMQContainer) context.getBean(getContainerClass());
                    assertCanConnect(container, "/", "orders", "billing");

                    // A reused container already has the virtual hosts: creating them again succeeds.
                    RabbitMqVirtualHosts.create(container, List.of("orders", "billing"), container.getAdminUsername());
                });
    }

    @Test
    @DisabledIfDockerUnavailable
    void virtualHostsCreatedInDiscoveredContainer() {
        DevServiceContainers.awaitNoDiscoverableContainer(getServiceName());
        try (var discoveredContainer = (RabbitMQContainer) createDiscoverableContainer("another-application")) {
            discoveredContainer.start();

            getContextRunner()
                    .withSystemProperties("arconia.bootstrap.mode=dev")
                    .withPropertyValues(
                            "arconia.dev.services.%s.reuse-strategy=framework".formatted(getServiceName()),
                            "arconia.dev.services.%s.virtual-hosts=orders".formatted(getServiceName()))
                    .run(context -> {
                        assertThat(context).doesNotHaveBean(getContainerClass());
                        assertCanConnect(discoveredContainer, "orders");
                    });
        }
    }

    private static void assertCanConnect(RabbitMQContainer container, String... virtualHosts) throws Exception {
        for (String virtualHost : virtualHosts) {
            var connectionFactory = new ConnectionFactory();
            connectionFactory.setUri(container.getAmqpUrl());
            connectionFactory.setUsername(container.getAdminUsername());
            connectionFactory.setPassword(container.getAdminPassword());
            connectionFactory.setVirtualHost(virtualHost);
            try (var connection = connectionFactory.newConnection()) {
                assertThat(connection.isOpen()).isTrue();
            }
        }
    }

}
