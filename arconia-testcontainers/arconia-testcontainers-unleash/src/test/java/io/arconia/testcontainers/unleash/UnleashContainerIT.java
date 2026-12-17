package io.arconia.testcontainers.unleash;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import com.github.dockerjava.api.model.Container;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.ContainerLaunchException;
import org.testcontainers.containers.Network;
import org.testcontainers.junit.jupiter.EnabledIfDockerAvailable;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for {@link UnleashContainer}.
 */
@EnabledIfDockerAvailable
class UnleashContainerIT {

    private static final DockerImageName IMAGE = DockerImageName.parse("unleashorg/unleash-server:8.4.0");
    private static final DockerImageName POSTGRES_IMAGE = DockerImageName.parse("postgres:19.0-alpine");

    @Test
    void containerStartsAndServesImportedFlagsWithoutAuthentication(@TempDir Path tempDir) throws Exception {
        // A file only its owner can read, as Files.createTempFile() creates, which Unleash can still import.
        Path importFile = Files.copy(Path.of(MountableFile.forClasspathResource("unleash-import.json").getResolvedPath()),
                tempDir.resolve("unleash-import.json"));
        Files.setPosixFilePermissions(importFile, PosixFilePermissions.fromString("rw-------"));
        try (var container = new UnleashContainer(IMAGE).withPostgresImage(POSTGRES_IMAGE)
                .withImportFile(MountableFile.forHostPath(importFile))) {
            container.start();
            assertThat(container.getCurrentContainerInfo().getState().getStatus()).isEqualTo("running");
            assertThat(container.getUnleashUrl()).startsWith("http://");
            assertThat(container.getApiUrl()).isEqualTo(container.getUnleashUrl() + "/api");

            var request = HttpRequest.newBuilder(URI.create(container.getApiUrl() + "/client/features")).GET().build();
            var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            assertThat(response.body()).contains("\"book-management\"", "\"order-management\"", "\"reporting\"", "\"tenantId\"");

            String networkId = container.getNetwork().getId();
            List<String> containerIds = containersOnNetwork(networkId);
            assertThat(containerIds).hasSize(2);

            container.stop();
            assertThat(existingContainers(containerIds)).isEmpty();
            assertThat(networkExists(networkId)).isFalse();
        }
    }

    @Test
    void containerKeepsProvidedNetworkWhenStopped() {
        try (var network = Network.newNetwork();
                var container = new UnleashContainer(IMAGE).withPostgresImage(POSTGRES_IMAGE).withNetwork(network)) {
            container.start();
            // Without a file to import, nothing about the import is configured.
            assertThat(container.getEnvMap()).doesNotContainKey("IMPORT_FILE");

            container.stop();
            assertThat(networkExists(network.getId())).isTrue();
        }
    }

    @Test
    void containersSharingNetworkUseTheirOwnPostgres() throws Exception {
        try (var network = Network.newNetwork();
                var withFlags = new UnleashContainer(IMAGE).withPostgresImage(POSTGRES_IMAGE).withNetwork(network)
                        .withImportFile(MountableFile.forClasspathResource("unleash-import.json"));
                var withoutFlags = new UnleashContainer(IMAGE).withPostgresImage(POSTGRES_IMAGE).withNetwork(network)) {
            withFlags.start();
            withoutFlags.start();

            var request = HttpRequest.newBuilder(URI.create(withoutFlags.getApiUrl() + "/client/features")).GET().build();
            var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
            assertThat(response.body()).doesNotContain("\"book-management\"");
        }
    }

    @Test
    void userEnvironmentTakesPrecedenceOverDefaults() {
        try (var container = new UnleashContainer(IMAGE).withPostgresImage(POSTGRES_IMAGE)
                .withEnv("CHECK_VERSION", "true")
                // The defaults are applied before Unleash is created, so it never runs and never checks its version.
                .withCreateContainerCmdModifier(cmd -> {
                    throw new IllegalStateException("Simulated failure");
                })) {
            assertThatThrownBy(container::start).isInstanceOf(ContainerLaunchException.class);
            assertThat(container.getEnvMap())
                    .containsEntry("CHECK_VERSION", "true")
                    .containsEntry("AUTH_TYPE", "none")
                    .containsEntry("SEND_TELEMETRY", "false");
        }
    }

    @Test
    void containerStopsPostgresWhenStartFails() {
        try (var network = Network.newNetwork();
                var container = new UnleashContainer(IMAGE).withPostgresImage(POSTGRES_IMAGE).withNetwork(network)
                        // Fails before the Unleash container is created, as a failed image pull does.
                        .withCreateContainerCmdModifier(cmd -> {
                            throw new IllegalStateException("Simulated failure");
                        })) {
            assertThatThrownBy(container::start).isInstanceOf(ContainerLaunchException.class);
            assertThat(containersOnNetwork(network.getId())).isEmpty();
        }
    }

    @Test
    void containerRejectsAnImageThatIsNotUnleash() {
        assertThatThrownBy(() -> new UnleashContainer(POSTGRES_IMAGE)).isInstanceOf(IllegalStateException.class);
    }

    private static List<String> containersOnNetwork(String networkId) {
        return DockerClientFactory.instance().client().listContainersCmd()
                .withShowAll(true)
                .withNetworkFilter(List.of(networkId))
                .exec()
                .stream()
                .map(Container::getId)
                .toList();
    }

    private static List<Container> existingContainers(List<String> containerIds) {
        return DockerClientFactory.instance().client().listContainersCmd()
                .withShowAll(true)
                .withIdFilter(containerIds)
                .exec();
    }

    private static boolean networkExists(String networkId) {
        return !DockerClientFactory.instance().client().listNetworksCmd()
                .withIdFilter(networkId)
                .exec()
                .isEmpty();
    }

}
