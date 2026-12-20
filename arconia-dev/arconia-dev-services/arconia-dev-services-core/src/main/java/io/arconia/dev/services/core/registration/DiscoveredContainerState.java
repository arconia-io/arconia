package io.arconia.dev.services.core.registration;

import java.util.Arrays;
import java.util.List;

import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.model.ExposedPort;

import org.jspecify.annotations.Nullable;
import org.testcontainers.containers.ContainerState;

/**
 * A discovered container as a Testcontainers {@link ContainerState}, so that an initializer can
 * work on it the way it works on a container the application starts: reading its host and
 * mapped ports, running commands inside it, and copying files into it.
 */
final class DiscoveredContainerState implements ContainerState {

    private final DiscoveredContainer container;

    @Nullable
    private InspectContainerResponse containerInfo;

    DiscoveredContainerState(DiscoveredContainer container) {
        this.container = container;
    }

    @Override
    public String getContainerId() {
        return container.getContainerInfo().getId();
    }

    @Override
    public String getHost() {
        return container.getHost();
    }

    /**
     * The details of the container from the container runtime, fetched the first time they are
     * needed.
     */
    @Override
    public InspectContainerResponse getContainerInfo() {
        InspectContainerResponse info = containerInfo;
        if (info == null) {
            info = getDockerClient().inspectContainerCmd(getContainerId()).exec();
            containerInfo = info;
        }
        return info;
    }

    @Override
    public List<Integer> getExposedPorts() {
        var config = getContainerInfo().getConfig();
        ExposedPort[] exposedPorts = (config != null) ? config.getExposedPorts() : null;
        if (exposedPorts == null) {
            return List.of();
        }
        return Arrays.stream(exposedPorts).map(ExposedPort::getPort).toList();
    }

}
