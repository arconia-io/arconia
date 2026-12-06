package io.arconia.dev.services.ollama;

import java.util.List;

import com.github.dockerjava.api.command.InspectContainerResponse;

import org.springframework.util.function.ThrowingConsumer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.ollama.OllamaContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * An {@link OllamaContainer} configured for use with Arconia Dev Services.
 */
final class ArconiaOllamaContainer extends OllamaContainer {

    private final ThrowingConsumer<ContainerState> initializer;

    static final String COMPATIBLE_IMAGE_NAME = "ollama/ollama";

    static final int OLLAMA_PORT = 11434;

    ArconiaOllamaContainer(OllamaDevServicesProperties properties, ThrowingConsumer<ContainerState> initializer) {
        super(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME));
        this.initializer = initializer;

        // Workaround for https://github.com/testcontainers/testcontainers-java/issues/9287
        // OllamaContainer assumes the nvidia runtime works if listed in docker info,
        // but Docker Desktop may inject a phantom nvidia runtime via WSL even without an NVIDIA GPU.
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            this.withCreateContainerCmdModifier(cmd -> {
                if (cmd.getHostConfig() != null) {
                    cmd.getHostConfig().withDeviceRequests(List.of());
                }
            });
        }

        // Testcontainers uses a shared wait strategy instance across all containers.
        // OllamaContainer doesn't set a wait strategy of its own, so when we customize
        // the startup timeout, it will be applied to all containers. Hence, we must
        // provide an explicit wait strategy.
        this.waitingFor(Wait.defaultWaitStrategy());
    }

    @Override
    protected void containerIsStarted(InspectContainerResponse containerInfo) {
        super.containerIsStarted(containerInfo);
        initializer.accept(this);
    }

}
