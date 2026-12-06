package io.arconia.dev.services.rabbitmq;

import java.util.List;

import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.ContainerState;

/**
 * Creates the virtual hosts the application needs in a RabbitMQ container, whether the
 * application started it or discovered it.
 */
final class RabbitMqVirtualHosts {

    private RabbitMqVirtualHosts() {
    }

    /**
     * Create the given virtual hosts and give the user full permissions in them. Both commands
     * succeed for a virtual host that already exists, so running them again changes nothing, and
     * the virtual hosts of other applications sharing the container are left as they are.
     */
    static void create(ContainerState container, List<String> virtualHosts, String username) throws Exception {
        for (String virtualHost : virtualHosts) {
            run(container, "rabbitmqctl", "add_vhost", virtualHost);
            run(container, "rabbitmqctl", "set_permissions", "-p", virtualHost, username, ".*", ".*", ".*");
        }
    }

    private static void run(ContainerState container, String... command) throws Exception {
        ExecResult result = container.execInContainer(command);
        if (result.getExitCode() != 0) {
            throw new IllegalStateException("Failed to run '%s': %s".formatted(String.join(" ", command), result.getStderr().strip()));
        }
    }

}
