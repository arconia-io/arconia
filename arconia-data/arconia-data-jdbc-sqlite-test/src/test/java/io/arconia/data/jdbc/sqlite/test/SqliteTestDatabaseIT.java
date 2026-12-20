package io.arconia.data.jdbc.sqlite.test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.data.jdbc.test.autoconfigure.DataJdbcTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.boot.jdbc.test.autoconfigure.JdbcTest;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for {@link SqliteTestDatabaseContextCustomizerFactory}, with the test
 * annotations of Spring Boot and a real SQLite database.
 */
class SqliteTestDatabaseIT {

    private static final String CONFIGURED_URL = "spring.datasource.url=jdbc:sqlite:build/application.db?foreign_keys=true";

    private static final String PLACEHOLDER_URL = "spring.datasource.url=${app.db.url:jdbc:sqlite:build/application.db}";

    private static final Path CONFIGURED_DATABASE = Path.of("build/application.db");

    @BeforeAll
    static void deleteConfiguredDatabase() throws IOException {
        Files.deleteIfExists(CONFIGURED_DATABASE);
    }

    @Nested
    @DataJdbcTest(properties = CONFIGURED_URL)
    class DataJdbcSlice {

        @Autowired
        private JdbcClient jdbcClient;

        @Test
        void usesTemporaryDatabaseKeepingParameters() {
            assertTemporaryDatabase(jdbcClient);
            assertThat(jdbcClient.sql("PRAGMA foreign_keys").query(Integer.class).single()).isEqualTo(1);
        }

    }

    @Nested
    @JdbcTest
    class JdbcSlice {

        @Autowired
        private JdbcClient jdbcClient;

        @Test
        void usesTemporaryDatabaseWhenNoUrl() {
            assertTemporaryDatabase(jdbcClient);
        }

    }

    @Nested
    @SpringBootTest(properties = CONFIGURED_URL)
    class FullApplication {

        @Autowired
        private JdbcClient jdbcClient;

        @Test
        void usesTemporaryDatabase() {
            assertTemporaryDatabase(jdbcClient);
        }

    }

    @Nested
    @DataJdbcTest(properties = PLACEHOLDER_URL)
    class DataJdbcSliceWithPlaceholder {

        @Autowired
        private JdbcClient jdbcClient;

        @Test
        void usesTemporaryDatabase() {
            assertTemporaryDatabase(jdbcClient);
        }

    }

    @Nested
    @SpringBootTest(properties = PLACEHOLDER_URL)
    class FullApplicationWithPlaceholder {

        @Autowired
        private JdbcClient jdbcClient;

        @Test
        void usesTemporaryDatabase() {
            assertTemporaryDatabase(jdbcClient);
        }

    }

    @Nested
    @DataJdbcTest(properties = CONFIGURED_URL)
    class DynamicProperties {

        @DynamicPropertySource
        static void sqliteProperties(DynamicPropertyRegistry registry) {
            registry.add("spring.datasource.url", () -> "jdbc:sqlite:build/dynamic.db");
        }

        @Autowired
        private DataSource dataSource;

        @Test
        void keepsDatabaseOfTheTest() throws Exception {
            assertThat(url(dataSource)).endsWith("dynamic.db");
        }

    }

    @Nested
    @DataJdbcTest(properties = "spring.datasource.url=jdbc:sqlite:build/fixture.db")
    @AutoConfigureTestDatabase(replace = Replace.NONE)
    class ReplaceNone {

        @Autowired
        private DataSource dataSource;

        @Test
        void keepsConfiguredDatabase() throws Exception {
            assertThat(url(dataSource)).endsWith("fixture.db");
        }

    }

    private static void assertTemporaryDatabase(JdbcClient jdbcClient) {
        String databaseFile = jdbcClient.sql("SELECT file FROM pragma_database_list WHERE name = 'main'")
                .query(String.class).single();
        assertThat(databaseFile).contains("arconia-sqlite-test").endsWith("test.db");
        assertThat(Files.exists(CONFIGURED_DATABASE)).isFalse();
    }

    private static String url(DataSource dataSource) throws Exception {
        try (var connection = dataSource.getConnection()) {
            return connection.getMetaData().getURL();
        }
    }

    @SpringBootApplication
    static class TestApplication {}

}
