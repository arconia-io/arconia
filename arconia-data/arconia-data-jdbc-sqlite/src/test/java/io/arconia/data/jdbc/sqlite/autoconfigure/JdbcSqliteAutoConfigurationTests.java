package io.arconia.data.jdbc.sqlite.autoconfigure;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.transaction.autoconfigure.TransactionManagerCustomizationAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.jdbc.support.SQLErrorCodeSQLExceptionTranslator;
import org.springframework.jdbc.support.SQLExceptionSubclassTranslator;
import org.springframework.jdbc.support.SQLExceptionTranslator;
import org.springframework.jdbc.support.SQLStateSQLExceptionTranslator;

import io.arconia.data.jdbc.sqlite.support.SqliteExceptionTranslator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link JdbcSqliteAutoConfiguration}.
 */
class JdbcSqliteAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JdbcSqliteAutoConfiguration.class, DataSourceAutoConfiguration.class,
                    JdbcTemplateAutoConfiguration.class, DataSourceTransactionManagerAutoConfiguration.class,
                    TransactionManagerCustomizationAutoConfiguration.class))
            .withPropertyValues("spring.datasource.url=jdbc:sqlite::memory:");

    @Test
    void exceptionTranslatorAppliedToJdbcTemplateAndTransactionManager() {
        contextRunner.run(context -> {
            SqliteExceptionTranslator exceptionTranslator = context.getBean(SqliteExceptionTranslator.class);
            assertThat(context.getBean(JdbcTemplate.class).getExceptionTranslator()).isSameAs(exceptionTranslator);
            assertThat(context.getBean(JdbcTransactionManager.class).getExceptionTranslator()).isSameAs(exceptionTranslator);
        });
    }

    @Test
    void exceptionTranslatorFallsBackToSpringDefault() {
        contextRunner.run(context -> assertThat(context.getBean(SqliteExceptionTranslator.class).getFallbackTranslator())
                .isInstanceOf(SQLExceptionSubclassTranslator.class));
    }

    @Test
    void exceptionTranslatorFallsBackToApplicationErrorCodes(@TempDir Path classpathRoot) throws Exception {
        Files.writeString(classpathRoot.resolve("sql-error-codes.xml"), """
                <?xml version="1.0" encoding="UTF-8"?>
                <beans xmlns="http://www.springframework.org/schema/beans"/>
                """);
        try (URLClassLoader classLoader = new URLClassLoader(new URL[] { classpathRoot.toUri().toURL() },
                getClass().getClassLoader())) {
            contextRunner.withClassLoader(classLoader).run(context -> assertThat(context
                    .getBean(SqliteExceptionTranslator.class).getFallbackTranslator())
                    .isInstanceOf(SQLErrorCodeSQLExceptionTranslator.class));
        }
    }

    @Test
    void exceptionTranslatorWhenCustom() {
        contextRunner.withUserConfiguration(CustomExceptionTranslatorConfiguration.class).run(context -> {
            assertThat(context).doesNotHaveBean(SqliteExceptionTranslator.class);
            assertThat(context.getBean(JdbcTemplate.class).getExceptionTranslator())
                    .isSameAs(context.getBean(SQLExceptionTranslator.class));
            assertThat(context.getBean(JdbcTransactionManager.class).getExceptionTranslator())
                    .isSameAs(context.getBean(SQLExceptionTranslator.class));
        });
    }

    @Test
    void exceptionTranslatorWhenNoDataSource() {
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(JdbcSqliteAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(SqliteExceptionTranslator.class);
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomExceptionTranslatorConfiguration {

        @Bean
        SQLExceptionTranslator customExceptionTranslator() {
            return new SQLStateSQLExceptionTranslator();
        }

    }

}
