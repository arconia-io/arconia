package io.arconia.dev.ui.modules.jdbc;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link JdbcDevUiModuleAutoConfiguration}, on an in-memory database.
 */
class JdbcDevUiModuleAutoConfigurationTests {

    private static final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class, JdbcDevUiModuleAutoConfiguration.class))
            .withPropertyValues("spring.datasource.generate-unique-name=true");

    /**
     * A data source is enough: the module doesn't need anything that builds on JDBC.
     */
    @Test
    void moduleIsContributedInDevModeToAnApplicationWithADataSource() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("jdbc");
                    assertThat(module.getTitle()).isEqualTo("JDBC");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("spring.datasource");
                    assertThat(module.getPages()).isEmpty();
                    // The versions are those of the driver and the connection pool.
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("H2 driver", "HikariCP");
                    assertThat(module.getLibraries()).extracting(library -> library.type().getName())
                            .containsExactly("org.h2.Driver", "com.zaxxer.hikari.HikariDataSource");
                    assertThat(module.getItems().get()).extracting(CardItem::getLabel)
                            .containsExactly("Database", "URL", "User", "Connection pool");
                });
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedToAnApplicationWithoutADataSource() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JdbcDevUiModuleAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedWithoutTheJdbcSupportOfSpringBoot() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JdbcDevUiModuleAutoConfiguration.class))
                .withBean(DataSource.class, SimpleDriverDataSource::new)
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader("org.springframework.boot.jdbc"))
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

}
