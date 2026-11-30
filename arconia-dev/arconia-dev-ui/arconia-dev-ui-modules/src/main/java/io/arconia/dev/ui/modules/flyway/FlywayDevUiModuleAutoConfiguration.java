package io.arconia.dev.ui.modules.flyway;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Contributes the Flyway module to the Dev UI.
 */
@AutoConfiguration(afterName = "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration")
@ConditionalOnDevMode
@ConditionalOnClass(Flyway.class)
@ConditionalOnBean(Flyway.class)
@Incubating
public final class FlywayDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule flywayDevUiModule(ListableBeanFactory beanFactory) {
        FlywayMigrations migrations = new FlywayMigrations(() -> beanFactory.getBeansOfType(Flyway.class, false, false));
        return DevUiModule.builder()
                .id("flyway")
                .title("Flyway")
                .description("Flyway is a database migration tool that evolves a schema through versioned and repeatable migrations, applied on startup.")
                .icon("bird")
                .documentation("https://documentation.red-gate.com/flyway")
                .propertiesPrefix("spring.flyway")
                .library("Flyway", Flyway.class)
                .status(migrations::status)
                .items(migrations::items)
                .action(FlywayMigrations.MIGRATE_ACTION, migrations::migrate)
                .action(FlywayMigrations.CLEAN_ACTION, migrations::clean)
                .page(migrations.versionedPage(), migrations::versionedCount)
                .page(migrations.repeatablePage(), migrations::repeatableCount)
                .build();
    }

}
