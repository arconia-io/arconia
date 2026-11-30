package io.arconia.dev.services.core.devui;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Integration tests for {@link ContainerLogs}, with a container that writes a line to each of
 * its outputs and then waits.
 */
@DisabledIfDockerUnavailable
class ContainerLogsIT {

    private static final DockerImageName IMAGE = DockerImageName.parse("nginx:alpine3.24");

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    private final GenericContainer<?> container = new GenericContainer<>(IMAGE)
            .withCommand("sh", "-c", "echo 'ready to serve'; echo 'careful with that' >&2; exec sleep 600")
            .waitingFor(Wait.forLogMessage(".*ready to serve.*", 1));

    private final List<String> lines = new CopyOnWriteArrayList<>();

    private Thread follower;

    @BeforeEach
    void startTheContainerAndFollowItsLog() {
        this.container.start();
        this.follower = new Thread(() -> {
            try {
                ContainerLogs.follow(this.container.getContainerId(), this.lines::add);
            } catch (Exception ex) {
                // Following ends with the interruption of the thread.
            }
        }, "container-logs-it");
        this.follower.start();
    }

    @AfterEach
    void stopFollowingAndTheContainer() throws InterruptedException {
        this.follower.interrupt();
        this.follower.join(TIMEOUT.toMillis());
        this.container.stop();
    }

    @Test
    void linesAlreadyWrittenAreToldFromBothOutputs() {
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(this.lines).contains("ready to serve", "careful with that"));
    }

    @Test
    void linesWrittenLaterAreToldAsTheyAreWritten() throws Exception {
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(this.lines).contains("ready to serve"));

        // What the first process of a container writes to its output is the log of the container.
        this.container.execInContainer("sh", "-c", "echo 'one more request' > /proc/1/fd/1");

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(this.lines).contains("one more request"));
    }

    @Test
    void followingEndsWhenTheThreadIsInterrupted() throws InterruptedException {
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(this.lines).isNotEmpty());

        this.follower.interrupt();
        this.follower.join(TIMEOUT.toMillis());

        assertThat(this.follower.isAlive()).isFalse();
    }

    @Test
    void followingEndsWhenTheContainerStops() throws InterruptedException {
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(this.lines).isNotEmpty());

        this.container.stop();
        this.follower.join(TIMEOUT.toMillis());

        assertThat(this.follower.isAlive()).isFalse();
    }

}
