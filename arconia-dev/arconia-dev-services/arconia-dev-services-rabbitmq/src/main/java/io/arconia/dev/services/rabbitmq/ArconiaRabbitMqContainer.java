package io.arconia.dev.services.rabbitmq;

import com.github.dockerjava.api.command.InspectContainerResponse;

import org.springframework.util.function.ThrowingConsumer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * A {@link RabbitMQContainer} configured for use with Arconia Dev Services.
 */
final class ArconiaRabbitMqContainer extends RabbitMQContainer {

    static final String COMPATIBLE_IMAGE_NAME = "rabbitmq";

    private final ThrowingConsumer<ContainerState> initializer;

    ArconiaRabbitMqContainer(RabbitMqDevServicesProperties properties, ThrowingConsumer<ContainerState> initializer) {
        super(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME));
        this.initializer = initializer;
        this.withAdminUser(properties.getUsername());
        this.withAdminPassword(properties.getPassword());
    }

    @Override
    protected void containerIsStarted(InspectContainerResponse containerInfo) {
        super.containerIsStarted(containerInfo);
        initializer.accept(this);
    }

}
