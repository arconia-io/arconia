package io.arconia.dev.services.mariadb;

import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.mariadb.MariaDBContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * A {@link MariaDBContainer} configured for use with Arconia Dev Services.
 */
final class ArconiaMariaDbContainer extends MariaDBContainer {

    /**
     * The line MariaDB logs once the server accepts connections on its port. On the first
     * startup, the database is initialized by a temporary server that logs port 0, so it
     * doesn't match.
     */
    static final String READY_REGEX = ".*port: 3306\\s.*";

    ArconiaMariaDbContainer(DockerImageName imageName) {
        super(imageName);
        this.waitingFor(Wait.forLogMessage(READY_REGEX, 1));
    }

    /**
     * Wait for the server with the wait strategy instead of a JDBC connection, so that the
     * container also starts when the application has no MariaDB JDBC driver.
     */
    @Override
    protected void waitUntilContainerStarted() {
        getWaitStrategy().waitUntilReady(this);
    }

}
