package io.arconia.testcontainers.redis;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import org.testcontainers.containers.ContainerLaunchException;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.AbstractWaitStrategy;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.containers.wait.strategy.WaitAllStrategy;
import org.testcontainers.utility.DockerImageName;

/**
 * A {@link GenericContainer} for Redis.
 * <p>
 * The container is ready once Redis answers on the port mapped to the host, which can lag behind the readiness
 * of Redis itself with Docker Desktop, Podman, and some Docker-in-Docker setups.
 */
public class RedisContainer extends GenericContainer<RedisContainer> {

    private static final DockerImageName DEFAULT_IMAGE_NAME = DockerImageName.parse("redis");

    private static final Duration DEFAULT_STARTUP_TIMEOUT = Duration.ofSeconds(60);

    /**
     * Port on which Redis accepts connections.
     */
    public static final int REDIS_PORT = 6379;

    /**
     * Creates a container for the given Redis image, compatible with {@code redis}.
     */
    public RedisContainer(DockerImageName imageName) {
        super(imageName);
        imageName.assertCompatibleWith(DEFAULT_IMAGE_NAME);
        addExposedPorts(REDIS_PORT);
        // The log message signals that Redis is ready inside the container, and the ping that clients
        // can reach it from the host.
        this.waitingFor(new WaitAllStrategy()
                .withStrategy(Wait.forLogMessage(".*Ready to accept connections.*\\n", 1))
                .withStrategy(new PingWaitStrategy())
                .withStartupTimeout(DEFAULT_STARTUP_TIMEOUT));
    }

    /**
     * Creates a container for the given Redis image, compatible with {@code redis}.
     */
    public RedisContainer(String imageName) {
        this(DockerImageName.parse(imageName));
    }

    /**
     * Returns the URL for connecting to Redis, such as {@code redis://localhost:32768}.
     */
    public String getRedisUrl() {
        return "redis://" + getHost() + ":" + getRedisPort();
    }

    /**
     * Returns the host port mapped to {@link #REDIS_PORT}.
     */
    public Integer getRedisPort() {
        return getMappedPort(REDIS_PORT);
    }

    /**
     * Waits until Redis answers a {@code PING} on its mapped port. With Docker Desktop, Podman, and some
     * Docker-in-Docker setups, the port is published through a proxy that accepts connections before Redis can
     * be reached, so a successful connection alone proves nothing. Any reply counts, including an error such as
     * {@code -NOAUTH} when Redis requires a password, since it comes from Redis. Unlike the port check of
     * Testcontainers, it keeps trying until the startup timeout, also on transient errors of the container
     * runtime.
     */
    static final class PingWaitStrategy extends AbstractWaitStrategy {

        private static final Duration SOCKET_TIMEOUT = Duration.ofSeconds(1);

        private static final Duration RETRY_INTERVAL = Duration.ofMillis(100);

        private static final byte[] PING = "PING\r\n".getBytes(StandardCharsets.US_ASCII);

        @Override
        protected void waitUntilReady() {
            String host = waitStrategyTarget.getHost();
            int port = waitStrategyTarget.getMappedPort(REDIS_PORT);
            Instant deadline = Instant.now().plus(startupTimeout);
            while (true) {
                IOException failure = null;
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress(host, port), (int) SOCKET_TIMEOUT.toMillis());
                    socket.setSoTimeout((int) SOCKET_TIMEOUT.toMillis());
                    socket.getOutputStream().write(PING);
                    // Replies start with + for a simple string, such as +PONG, or with - for an error.
                    int reply = socket.getInputStream().read();
                    if (reply == '+' || reply == '-') {
                        return;
                    }
                } catch (IOException ex) {
                    failure = ex;
                }
                if (Instant.now().isAfter(deadline)) {
                    throw new ContainerLaunchException(
                            "Timed out waiting for Redis to answer on %s:%d".formatted(host, port), failure);
                }
                try {
                    Thread.sleep(RETRY_INTERVAL);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new ContainerLaunchException("Interrupted while waiting for Redis to answer", ex);
                }
            }
        }

    }

}
