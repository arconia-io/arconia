package io.arconia.dev.services.mariadb;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link ArconiaMariaDbContainer}.
 */
class ArconiaMariaDbContainerTests {

    // Testcontainers matches each log frame in DOTALL mode.
    private static final Pattern READY = Pattern.compile("(?s)" + ArconiaMariaDbContainer.READY_REGEX);

    @Test
    void readyRegexMatchesTheServerAcceptingConnectionsOnItsPort() {
        assertThat(isReady("Version: '13.1.2-MariaDB-ubu2604'  socket: '/run/mysqld/mysqld.sock'  port: 3306  mariadb.org binary distribution\n"))
                .isTrue();
    }

    @Test
    void readyRegexMatchesWhenTheServerLogsBothLinesInOneFrame() {
        assertThat(isReady("2026-12-04 22:32:26 0 [Note] mariadbd: ready for connections.\n"
                + "Version: '13.1.2-MariaDB-ubu2604'  socket: '/run/mysqld/mysqld.sock'  port: 3306  mariadb.org binary distribution\n"))
                .isTrue();
    }

    @Test
    void readyRegexDoesNotMatchTheTemporaryServerInitializingTheDatabase() {
        assertThat(isReady("Version: '13.1.2-MariaDB-ubu2604'  socket: '/run/mysqld/mysqld.sock'  port: 0  mariadb.org binary distribution\n"))
                .isFalse();
    }

    private static boolean isReady(String logFrame) {
        return READY.matcher(logFrame).matches();
    }

}
