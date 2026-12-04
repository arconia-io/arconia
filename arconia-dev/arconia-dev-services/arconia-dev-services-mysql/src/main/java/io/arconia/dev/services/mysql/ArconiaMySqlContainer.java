package io.arconia.dev.services.mysql;

import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * A {@link MySQLContainer} configured for use with Arconia Dev Services.
 */
final class ArconiaMySqlContainer extends MySQLContainer {

    /**
     * The line MySQL logs once the server accepts connections on its port. On the first
     * startup, the database is initialized by a temporary server that logs port 0, and the
     * X Plugin logs port 33060, so neither of them matches.
     */
    static final String READY_REGEX = ".*port: 3306\\s.*";

    ArconiaMySqlContainer(DockerImageName imageName) {
        super(imageName);
        this.waitingFor(Wait.forLogMessage(READY_REGEX, 1));
    }

    /**
     * Wait for the server with the wait strategy instead of a JDBC connection, so that the
     * container also starts when the application has no MySQL JDBC driver.
     */
    @Override
    protected void waitUntilContainerStarted() {
        getWaitStrategy().waitUntilReady(this);
    }

}
