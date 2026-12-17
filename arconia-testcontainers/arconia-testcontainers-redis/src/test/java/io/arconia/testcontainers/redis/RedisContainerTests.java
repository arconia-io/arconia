package io.arconia.testcontainers.redis;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.ContainerLaunchException;
import org.testcontainers.containers.wait.strategy.WaitStrategyTarget;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link RedisContainer}.
 */
class RedisContainerTests {

    @Nested
    class PingWaitStrategy {

        @Test
        void waitsUntilTimeoutWhenConnectionsAreAcceptedButNotAnswered() throws IOException {
            // As the port proxy of Docker Desktop and Podman does before Redis can be reached.
            try (var server = new FakeServer(null)) {
                var strategy = new RedisContainer.PingWaitStrategy().withStartupTimeout(Duration.ofMillis(500));

                assertThatThrownBy(() -> strategy.waitUntilReady(server.target()))
                        .isInstanceOf(ContainerLaunchException.class)
                        .hasMessageContaining("Timed out waiting for Redis to answer");
            }
        }

        @Test
        void isReadyWhenRedisAnswers() throws IOException {
            try (var server = new FakeServer("+PONG\r\n")) {
                var strategy = new RedisContainer.PingWaitStrategy().withStartupTimeout(Duration.ofSeconds(5));

                assertThatCode(() -> strategy.waitUntilReady(server.target())).doesNotThrowAnyException();
            }
        }

        @Test
        void isReadyWhenRedisAnswersWithAnError() throws IOException {
            try (var server = new FakeServer("-NOAUTH Authentication required.\r\n")) {
                var strategy = new RedisContainer.PingWaitStrategy().withStartupTimeout(Duration.ofSeconds(5));

                assertThatCode(() -> strategy.waitUntilReady(server.target())).doesNotThrowAnyException();
            }
        }

    }

    /**
     * Accepts connections and answers each with the given reply, or closes it without answering.
     */
    private static final class FakeServer implements AutoCloseable {

        private final ServerSocket serverSocket;

        private final Thread acceptor;

        FakeServer(String reply) throws IOException {
            serverSocket = new ServerSocket(0, 50, InetAddress.getLoopbackAddress());
            acceptor = Thread.ofVirtual().start(() -> {
                while (!serverSocket.isClosed()) {
                    try (Socket socket = serverSocket.accept()) {
                        if (reply != null) {
                            socket.getOutputStream().write(reply.getBytes(StandardCharsets.US_ASCII));
                        }
                    } catch (IOException ex) {
                        // Closed by the test.
                    }
                }
            });
        }

        WaitStrategyTarget target() {
            WaitStrategyTarget target = mock(WaitStrategyTarget.class);
            given(target.getHost()).willReturn(InetAddress.getLoopbackAddress().getHostAddress());
            given(target.getMappedPort(RedisContainer.REDIS_PORT)).willReturn(serverSocket.getLocalPort());
            return target;
        }

        @Override
        public void close() throws IOException {
            serverSocket.close();
            acceptor.interrupt();
        }

    }

}
