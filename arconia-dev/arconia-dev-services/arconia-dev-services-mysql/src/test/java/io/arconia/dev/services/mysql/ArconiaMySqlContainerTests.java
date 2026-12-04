package io.arconia.dev.services.mysql;

import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link ArconiaMySqlContainer}.
 */
class ArconiaMySqlContainerTests {

    // Testcontainers matches each log frame in DOTALL mode.
    private static final Pattern READY = Pattern.compile("(?s)" + ArconiaMySqlContainer.READY_REGEX);

    @Test
    void readyRegexMatchesTheServerAcceptingConnectionsOnItsPort() {
        assertThat(isReady("2026-12-04T22:32:18.369021Z 0 [System] [MY-010931] [Server] /usr/sbin/mysqld: ready for connections. "
                + "Version: '26.10.0'  socket: '/var/run/mysqld/mysqld.sock'  port: 3306  MySQL Community Server - GPL.\n")).isTrue();
    }

    @Test
    void readyRegexDoesNotMatchTheTemporaryServerInitializingTheDatabase() {
        assertThat(isReady("2026-12-04T22:32:16.279430Z 0 [System] [MY-010931] [Server] /usr/sbin/mysqld: ready for connections. "
                + "Version: '26.10.0'  socket: '/var/run/mysqld/mysqld.sock'  port: 0  MySQL Community Server - GPL.\n")).isFalse();
    }

    @Test
    void readyRegexDoesNotMatchTheXPlugin() {
        assertThat(isReady("2026-12-04T22:32:18.368991Z 0 [System] [MY-011323] [Server] X Plugin ready for connections. "
                + "Bind-address: '::' port: 33060, socket: /var/run/mysqld/mysqlx.sock\n")).isFalse();
    }

    private static boolean isReady(String logFrame) {
        return READY.matcher(logFrame).matches();
    }

}
