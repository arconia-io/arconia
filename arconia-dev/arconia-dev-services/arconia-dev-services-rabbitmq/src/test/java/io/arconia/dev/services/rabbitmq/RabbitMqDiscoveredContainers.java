package io.arconia.dev.services.rabbitmq;

import java.util.List;
import java.util.Map;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.core.registration.DiscoveredContainer;

/**
 * RabbitMQ containers as discovered from another application, for the tests of the
 * connection details factories.
 */
final class RabbitMqDiscoveredContainers {

    static final String HOST = "docker.host";

    static final int AMQP_MAPPED_PORT = 49152;

    private RabbitMqDiscoveredContainers() {}

    /**
     * A container publishing the AMQP port.
     */
    static DiscoveredContainer discoveredContainer(RabbitMqDevServicesProperties properties) {
        return DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id("abc123")
                .imageName("rabbitmq:latest")
                .labels(Map.of(DevServiceLabels.NAME, RabbitMqDevServicesAutoConfiguration.SERVICE_NAME))
                .ports(List.of(
                        new ContainerInfo.ContainerPort("0.0.0.0", RabbitMqDevServicesAutoConfiguration.AMQP_PORT, AMQP_MAPPED_PORT, "tcp")))
                .state("running")
                .status("running")
                .build()).host(HOST).properties(properties).build();
    }

    static RabbitMqDevServicesProperties credentials(String username, String password) {
        var properties = new RabbitMqDevServicesProperties();
        properties.setUsername(username);
        properties.setPassword(password);
        return properties;
    }

}
