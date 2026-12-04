package io.arconia.dev.services.ollama;

import java.util.List;
import java.util.Map;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.core.registration.DiscoveredContainer;

/**
 * Ollama containers as discovered from another application, for the tests of the
 * connection details factories.
 */
final class OllamaDiscoveredContainers {

    private OllamaDiscoveredContainers() {}

    /**
     * A container reachable at {@code docker.host:49152}.
     */
    static DiscoveredContainer discoveredContainer(OllamaDevServicesProperties properties) {
        return DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id("abc123")
                .imageName("ollama/ollama:latest")
                .labels(Map.of(DevServiceLabels.NAME, OllamaDevServicesAutoConfiguration.SERVICE_NAME))
                .ports(List.of(new ContainerInfo.ContainerPort("0.0.0.0", ArconiaOllamaContainer.OLLAMA_PORT, 49152, "tcp")))
                .state("running")
                .status("running")
                .build()).host("docker.host").properties(properties).build();
    }

}
