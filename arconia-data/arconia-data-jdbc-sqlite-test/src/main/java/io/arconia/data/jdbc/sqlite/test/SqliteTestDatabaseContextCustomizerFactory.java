package io.arconia.data.jdbc.sqlite.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.support.BeanDefinitionRegistry;
import org.springframework.beans.factory.support.BeanDefinitionRegistryPostProcessor;
import org.springframework.beans.factory.support.DefaultSingletonBeanRegistry;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.BoundPropertiesTrackingBindHandler;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationProperty;
import org.springframework.boot.origin.PropertySourceOrigin;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.MergedContextConfiguration;
import org.springframework.util.FileSystemUtils;
import org.springframework.util.StringUtils;

/**
 * Gives each test application context a temporary SQLite database of its own, whatever SQLite
 * JDBC URL the application configures, so that tests never use the database of the application.
 * The parameters of the configured URL, such as {@code foreign_keys=true}, are kept.
 * <p>
 * A test keeps its own database in the ways Spring Boot recognizes for its test database
 * replacement: a JDBC URL from a {@code @DynamicPropertySource} method, a Testcontainers JDBC
 * URL, or the {@code spring.test.database.replace} property, which
 * {@code @AutoConfigureTestDatabase} sets. A JDBC URL for another database is kept too, and so
 * are connection details beans, which Spring Boot prefers to the JDBC URL.
 */
class SqliteTestDatabaseContextCustomizerFactory implements ContextCustomizerFactory {

    @Override
    public ContextCustomizer createContextCustomizer(Class<?> testClass, List<ContextConfigurationAttributes> configAttributes) {
        return new SqliteTestDatabaseContextCustomizer();
    }

    static final class SqliteTestDatabaseContextCustomizer implements ContextCustomizer {

        /**
         * The database is set up when the application context refreshes, since other context
         * customizers, such as the one for {@code @DynamicPropertySource} methods, may add
         * their properties after this one runs.
         */
        @Override
        public void customizeContext(ConfigurableApplicationContext context, MergedContextConfiguration mergedConfig) {
            context.addBeanFactoryPostProcessor(new SqliteTestDatabasePostProcessor(context.getEnvironment()));
        }

        // The customizer has no state, so all its instances share the cached application contexts.

        @Override
        public boolean equals(@Nullable Object other) {
            return other != null && getClass() == other.getClass();
        }

        @Override
        public int hashCode() {
            return getClass().hashCode();
        }

    }

    static final class SqliteTestDatabasePostProcessor implements BeanDefinitionRegistryPostProcessor {

        static final String PROPERTY_SOURCE_NAME = "arconia-data-jdbc-sqlite-test";

        private static final Logger logger = LoggerFactory.getLogger(SqliteTestDatabasePostProcessor.class);

        private static final String URL_PROPERTY = "spring.datasource.url";

        private static final String REPLACE_PROPERTY = "spring.test.database.replace";

        private static final String SQLITE_URL_PREFIX = "jdbc:sqlite:";

        private static final String DYNAMIC_VALUES_PROPERTY_SOURCE_CLASS =
                "org.springframework.test.context.support.DynamicValuesPropertySource";

        private final ConfigurableEnvironment environment;

        SqliteTestDatabasePostProcessor(ConfigurableEnvironment environment) {
            this.environment = environment;
        }

        /**
         * Runs before the configuration classes are processed, so that the conditions of
         * Spring Boot's test database replacement see the properties set here.
         */
        @Override
        public void postProcessBeanDefinitionRegistry(BeanDefinitionRegistry registry) {
            if (environment.containsProperty(REPLACE_PROPERTY)) {
                return;
            }
            ConfigurationProperty configuredUrl = findConfiguredUrl();
            if (configuredUrl != null && !isReplaceable(configuredUrl)) {
                return;
            }
            Path databaseDirectory = createDatabaseDirectory();
            String url = SQLITE_URL_PREFIX + databaseDirectory.resolve("test.db") + parameters(configuredUrl);
            // Spring Boot would otherwise replace the data source of a test slice with an embedded database.
            environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME,
                    Map.of(URL_PROPERTY, url, REPLACE_PROPERTY, "none")));
            // Registered before any other bean, so it runs after the data source is closed.
            if (registry instanceof DefaultSingletonBeanRegistry singletonBeanRegistry) {
                singletonBeanRegistry.registerDisposableBean(PROPERTY_SOURCE_NAME,
                        () -> FileSystemUtils.deleteRecursively(databaseDirectory));
            }
            logger.info("Using a temporary SQLite database for tests: {}", url);
        }

        /**
         * Returns the configured JDBC URL with its placeholders resolved, together with its
         * origin. A blank URL counts as not configured, as in Spring Boot.
         */
        private @Nullable ConfigurationProperty findConfiguredUrl() {
            List<ConfigurationProperty> bound = new ArrayList<>();
            String url = Binder.get(environment, new BoundPropertiesTrackingBindHandler(bound::add))
                    .bind(URL_PROPERTY, Bindable.of(String.class))
                    .orElse("");
            if (!StringUtils.hasText(url)) {
                return null;
            }
            // The tracked property holds the value before its placeholders are resolved.
            ConfigurationProperty property = bound.getFirst();
            return new ConfigurationProperty(property.getName(), url, property.getOrigin());
        }

        /**
         * Whether the configured JDBC URL is one for SQLite that the test didn't provide with a
         * {@code @DynamicPropertySource} method.
         */
        private static boolean isReplaceable(ConfigurationProperty configuredUrl) {
            if (!configuredUrl.getValue().toString().startsWith(SQLITE_URL_PREFIX)) {
                return false;
            }
            return !(configuredUrl.getOrigin() instanceof PropertySourceOrigin origin
                    && DYNAMIC_VALUES_PROPERTY_SOURCE_CLASS.equals(origin.getPropertySource().getClass().getName()));
        }

        /**
         * Returns the parameters of the configured JDBC URL, unless it's for an in-memory
         * database, whose parameters don't apply to a database file.
         */
        private static String parameters(@Nullable ConfigurationProperty configuredUrl) {
            if (configuredUrl == null) {
                return "";
            }
            String url = configuredUrl.getValue().toString();
            int parametersStart = url.indexOf('?');
            if (parametersStart < 0 || url.contains(":memory:") || url.contains("mode=memory")) {
                return "";
            }
            return url.substring(parametersStart);
        }

        private static Path createDatabaseDirectory() {
            try {
                return Files.createTempDirectory("arconia-sqlite-test");
            } catch (IOException ex) {
                throw new UncheckedIOException("Could not create a directory for the SQLite test database", ex);
            }
        }

    }

}
