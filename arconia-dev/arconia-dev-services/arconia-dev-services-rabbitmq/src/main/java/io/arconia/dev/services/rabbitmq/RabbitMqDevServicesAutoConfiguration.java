package io.arconia.dev.services.rabbitmq;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.util.function.ThrowingConsumer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.rabbitmq.RabbitMQContainer;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.rabbitmq.RabbitMqDevServicesAutoConfiguration.RabbitMqDevServicesRegistrar;

/**
 * Auto-configuration for RabbitMQ Dev Services.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("rabbitmq")
@EnableConfigurationProperties(RabbitMqDevServicesProperties.class)
@Import(RabbitMqDevServicesRegistrar.class)
public final class RabbitMqDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "rabbitmq";

    static final int AMQP_PORT = 5672;

    static final int HTTP_PORT = 15672;

    static RabbitMQContainer createContainer(RabbitMqDevServicesProperties properties) {
        return new ArconiaRabbitMqContainer(properties, initializer(properties));
    }

    /**
     * What brings a RabbitMQ container to the state the application needs, whether the
     * application started it or discovered it: the configured virtual hosts.
     */
    static ThrowingConsumer<ContainerState> initializer(RabbitMqDevServicesProperties properties) {
        return container -> RabbitMqVirtualHosts.create(container, properties.getVirtualHosts(), properties.getUsername());
    }

    static class RabbitMqDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(RabbitMqDevServicesProperties.CONFIG_PREFIX, RabbitMqDevServicesProperties.class);

            registry.registerDevService(service -> service
                    .name(SERVICE_NAME)
                    .title("RabbitMQ")
                    .description("Open-source message broker for asynchronous messaging and streaming.")
                    .icon("rabbit")
                    .properties(properties)
                    .container(RabbitMQContainer.class, () -> createContainer(properties))
                    .port(AMQP_PORT)
                    .additionalPort(HTTP_PORT, properties.getManagementConsolePort())
                    .link("RabbitMQ Management Console", HTTP_PORT)
                    .initializer(initializer(properties)));
        }

    }

}
