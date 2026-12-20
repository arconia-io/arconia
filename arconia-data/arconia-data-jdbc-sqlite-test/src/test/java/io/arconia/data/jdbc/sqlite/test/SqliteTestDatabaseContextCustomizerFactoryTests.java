package io.arconia.data.jdbc.sqlite.test;

import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.core.io.support.SpringFactoriesLoader;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;

import io.arconia.data.jdbc.sqlite.test.SqliteTestDatabaseContextCustomizerFactory.SqliteTestDatabasePostProcessor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link SqliteTestDatabaseContextCustomizerFactory}.
 */
class SqliteTestDatabaseContextCustomizerFactoryTests {

    private static final String URL = "spring.datasource.url";

    private static final String REPLACE = "spring.test.database.replace";

    private final SqliteTestDatabaseContextCustomizerFactory factory = new SqliteTestDatabaseContextCustomizerFactory();

    private final GenericApplicationContext context = new GenericApplicationContext();

    @AfterEach
    void closeContext() {
        context.close();
    }

    @Test
    void registeredAsContextCustomizerFactory() {
        List<ContextCustomizerFactory> factories = SpringFactoriesLoader
                .loadFactories(ContextCustomizerFactory.class, getClass().getClassLoader());

        assertThat(factories).hasAtLeastOneElementOfType(SqliteTestDatabaseContextCustomizerFactory.class);
    }

    @Test
    void customizersShareCachedContexts() {
        assertThat(customizer()).isEqualTo(customizer()).hasSameHashCodeAs(customizer());
    }

    @Test
    void temporaryDatabaseWhenNoUrl() {
        Environment environment = refresh();

        assertThat(environment.getProperty(URL)).startsWith("jdbc:sqlite:").endsWith("test.db");
        assertThat(environment.getProperty(REPLACE)).isEqualTo("none");
    }

    @Test
    void temporaryDatabaseReplacesConfiguredUrlKeepingParameters() {
        TestPropertyValues.of(URL + "=jdbc:sqlite:./data/app.db?journal_mode=WAL&foreign_keys=true").applyTo(context);

        assertThat(refresh().getProperty(URL))
                .startsWith("jdbc:sqlite:")
                .doesNotContain("app.db")
                .endsWith("test.db?journal_mode=WAL&foreign_keys=true");
    }

    @Test
    void temporaryDatabaseReplacesUrlFromPlaceholderKeepingParameters() {
        TestPropertyValues.of(URL + "=${app.db.url:jdbc:sqlite:./data/app.db?foreign_keys=true}").applyTo(context);

        assertThat(refresh().getProperty(URL))
                .startsWith("jdbc:sqlite:")
                .endsWith("test.db?foreign_keys=true");
    }

    @Test
    void temporaryDatabaseWhenUrlIsBlank() {
        TestPropertyValues.of(URL + "=${app.db.url:}").applyTo(context);

        assertThat(refresh().getProperty(URL)).startsWith("jdbc:sqlite:").endsWith("test.db");
    }

    @Test
    void urlOfAnotherDatabaseFromPlaceholderIsKept() {
        TestPropertyValues.of(URL + "=${app.db.url}", "app.db.url=jdbc:postgresql://localhost/app").applyTo(context);

        Environment environment = refresh();

        assertThat(environment.getProperty(URL)).isEqualTo("jdbc:postgresql://localhost/app");
        assertThat(environment.containsProperty(REPLACE)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "jdbc:sqlite::memory:?foreign_keys=true", "jdbc:sqlite:file:app?mode=memory&cache=shared" })
    void temporaryDatabaseReplacesInMemoryUrlDroppingParameters(String url) {
        TestPropertyValues.of(URL + "=" + url).applyTo(context);

        assertThat(refresh().getProperty(URL)).startsWith("jdbc:sqlite:").endsWith("test.db");
    }

    @ParameterizedTest
    @ValueSource(strings = { "jdbc:postgresql://localhost/app", "jdbc:tc:postgresql:///app" })
    void urlOfAnotherDatabaseIsKept(String url) {
        TestPropertyValues.of(URL + "=" + url).applyTo(context);

        Environment environment = refresh();

        assertThat(environment.getProperty(URL)).isEqualTo(url);
        assertThat(environment.containsProperty(REPLACE)).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "none", "NONE", "any", "auto-configured" })
    void urlIsKeptWhenReplacementIsConfigured(String replace) {
        TestPropertyValues.of(URL + "=jdbc:sqlite:app.db", REPLACE + "=" + replace).applyTo(context);

        Environment environment = refresh();

        assertThat(environment.getProperty(URL)).isEqualTo("jdbc:sqlite:app.db");
        assertThat(environment.getProperty(REPLACE)).isEqualTo(replace);
    }

    @Test
    void temporaryDatabaseDeletedWhenContextCloses() {
        Path databaseDirectory = Path.of(refresh().getProperty(URL).substring("jdbc:sqlite:".length())).getParent();
        assertThat(databaseDirectory).isDirectory();

        context.close();

        assertThat(databaseDirectory).doesNotExist();
    }

    private Environment refresh() {
        customizer().customizeContext(context, mock(MergedContextConfiguration.class));
        context.refresh();
        assertThat(context.getBeanFactoryPostProcessors()).hasExactlyElementsOfTypes(SqliteTestDatabasePostProcessor.class);
        return context.getEnvironment();
    }

    private ContextCustomizer customizer() {
        return factory.createContextCustomizer(getClass(), List.of());
    }

}
