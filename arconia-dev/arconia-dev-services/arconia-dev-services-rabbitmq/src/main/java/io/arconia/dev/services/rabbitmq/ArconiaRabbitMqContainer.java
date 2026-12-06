package io.arconia.dev.services.rabbitmq;

import java.io.IOException;

import com.github.dockerjava.api.command.InspectContainerResponse;

import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * A {@link RabbitMQContainer} configured for use with Arconia Dev Services.
 */
final class ArconiaRabbitMqContainer extends RabbitMQContainer {

    static final String COMPATIBLE_IMAGE_NAME = "rabbitmq";

    private final RabbitMqDevServicesProperties properties;

    ArconiaRabbitMqContainer(RabbitMqDevServicesProperties properties) {
        super(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME));
        this.properties = properties;
        this.withAdminUser(properties.getUsername());
        this.withAdminPassword(properties.getPassword());
    }

    @Override
    protected void containerIsStarted(InspectContainerResponse containerInfo) {
        super.containerIsStarted(containerInfo);
        createVirtualHosts();
    }

    /**
     * Create the configured virtual hosts and give the configured user full permissions in
     * them. Both commands succeed for a virtual host that already exists, as in a reused
     * container.
     */
    void createVirtualHosts() {
        for (String virtualHost : properties.getVirtualHosts()) {
            run("rabbitmqctl", "add_vhost", virtualHost);
            run("rabbitmqctl", "set_permissions", "-p", virtualHost, properties.getUsername(), ".*", ".*", ".*");
        }
    }

    private void run(String... command) {
        ExecResult result;
        try {
            result = execInContainer(command);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to run '%s' in the RabbitMQ Dev Service".formatted(String.join(" ", command)), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while running '%s' in the RabbitMQ Dev Service".formatted(String.join(" ", command)), ex);
        }
        if (result.getExitCode() != 0) {
            throw new IllegalStateException("Failed to run '%s' in the RabbitMQ Dev Service: %s"
                    .formatted(String.join(" ", command), result.getStderr().strip()));
        }
    }

}
