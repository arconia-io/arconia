package io.arconia.dev.services.ollama;

import java.util.List;
import java.util.Locale;

import com.github.dockerjava.api.command.InspectContainerResponse;

import org.jspecify.annotations.Nullable;
import org.springframework.util.function.ThrowingConsumer;
import org.testcontainers.DockerClientFactory;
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
        if (startsWithoutGpu(System.getProperty("os.name", ""), DockerClientFactory.instance().getInfo().getKernelVersion())) {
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

    /**
     * Whether the container starts without access to the GPUs: when the application runs on
     * Windows, or when Docker runs on the WSL2 kernel, whatever the application runs on, as
     * with Docker Desktop on Windows or an application in a WSL2 distribution. Docker Desktop
     * declares the NVIDIA runtime there even on machines without an NVIDIA GPU, and a container
     * asking for a GPU then fails to start. Developers with an NVIDIA GPU give the container
     * access to it with a customizer.
     */
    static boolean startsWithoutGpu(String osName, @Nullable String dockerKernelVersion) {
        boolean windows = osName.toLowerCase(Locale.ROOT).startsWith("windows");
        boolean wsl = dockerKernelVersion != null && dockerKernelVersion.toLowerCase(Locale.ROOT).contains("microsoft");
        return windows || wsl;
    }

    @Override
    protected void containerIsStarted(InspectContainerResponse containerInfo) {
        super.containerIsStarted(containerInfo);
        initializer.accept(this);
    }

}
