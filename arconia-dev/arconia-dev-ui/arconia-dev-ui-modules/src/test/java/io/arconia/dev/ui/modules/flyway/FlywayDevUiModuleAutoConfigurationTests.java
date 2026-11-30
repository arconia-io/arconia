package io.arconia.dev.ui.modules.flyway;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.FlywayException;
import org.flywaydb.core.api.MigrationInfoService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.dev.ui.api.ActionItem;
import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * Unit tests for {@link FlywayDevUiModuleAutoConfiguration}, using the migrations in the
 * {@code db/flyway-tests} folder, two versioned and one repeatable, on an in-memory database.
 */
class FlywayDevUiModuleAutoConfigurationTests {

    private static final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class, FlywayAutoConfiguration.class,
                    FlywayDevUiModuleAutoConfiguration.class))
            .withPropertyValues("spring.datasource.generate-unique-name=true", "spring.flyway.locations=classpath:db/flyway-tests");

    @Test
    void moduleIsContributedInDevModeToAnApplicationWithFlyway() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("flyway");
                    assertThat(module.getTitle()).isEqualTo("Flyway");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("spring.flyway");
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Flyway");
                    assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("versioned-migrations", "repeatable-migrations");
                    assertThat(module.getPages().get(0).count().get()).isEqualTo(2);
                    assertThat(module.getPages().get(1).count().get()).isEqualTo(1);
                    assertThat(module.getStatus().get()).isEqualTo(Status.success("Up to date"));
                    assertThat(module.getItems().get()).containsExactly(
                            InfoItem.of("Current version", "2"),
                            InfoItem.builder().label("Locations").value("classpath:db/flyway-tests").code(true).build());
                });
    }

    /**
     * The versioned migrations are listed in version order.
     */
    @Test
    void versionedMigrationsAreListedInTheOrderOfTheirVersions() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    List<TableRow> rows = rows(module, 0);

                    assertThat(((TablePage) module.getPages().get(0).page()).getColumns())
                            .containsExactly("Version", "Description", "Type", "State", "Installed on");
                    assertThat(rows).hasSize(2);
                    assertThat(texts(rows.get(0))).startsWith("1", "create notes", "SQL", "Success");
                    assertThat(texts(rows.get(1))).startsWith("2", "add note title", "SQL", "Success");
                    assertThat(rows).allSatisfy(row -> {
                        assertThat(row.getCells().get(0)).isInstanceOf(TableCell.Badge.class);
                        assertThat(row.getCells().get(3)).isEqualTo(TableCell.status(Status.success("Success")));
                        assertThat(row.getCells().get(4).text()).matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}");
                    });
                    assertThat(detail(rows.get(0), "Script")).containsExactly("V1__create_notes.sql");
                    assertThat(rows.get(0).getDetails()).extracting(InfoItem::getLabel)
                            .containsExactly("Script", "Location", "Checksum", "Installed by", "Execution time");
                });
    }

    /**
     * The repeatable migrations have no version, and have their own page.
     */
    @Test
    void repeatableMigrationsAreListedOnTheirOwnPage() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    List<TableRow> rows = rows(module, 1);

                    assertThat(((TablePage) module.getPages().get(1).page()).getColumns())
                            .containsExactly("Description", "Type", "State", "Last applied");
                    assertThat(rows).singleElement().satisfies(row -> {
                        assertThat(texts(row)).startsWith("note titles", "SQL", "Success");
                        assertThat(detail(row, "Script")).containsExactly("R__note_titles.sql");
                    });
                });
    }

    /**
     * An application can decide when to migrate. Until it does, its migrations are pending,
     * and the card shows how many.
     */
    @Test
    void migrationsThatAreNotAppliedYetArePending() {
        contextRunner
                .withBean(FlywayMigrationStrategy.class, () -> flyway -> { })
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    List<TableRow> rows = rows(module, 0);

                    assertThat(module.getStatus().get()).isEqualTo(Status.warning("3 pending"));
                    assertThat(module.getItems().get().getFirst()).isEqualTo(InfoItem.of("Current version", "None"));
                    assertThat(rows).extracting(row -> row.getCells().get(3)).containsOnly(TableCell.status(Status.warning("Pending")));
                    assertThat(rows).extracting(row -> row.getCells().get(4).text()).containsOnly("");
                    assertThat(rows(module, 1)).extracting(row -> row.getCells().get(2).text()).containsExactly("Pending");
                });
    }

    /**
     * The Migrate action is available while migrations are pending, and applies them.
     */
    @Test
    void pendingMigrationsAreAppliedWhenAsked() {
        contextRunner
                .withBean(FlywayMigrationStrategy.class, () -> flyway -> { })
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getItems().get()).last().isEqualTo(ActionItem.builder().label("Migrate").action("migrate").icon("play")
                            .message("The pending migrations were applied").build());

                    module.getActions().get("migrate").run();

                    assertThat(module.getStatus().get()).isEqualTo(Status.success("Up to date"));
                    assertThat(module.getItems().get()).extracting(CardItem::getLabel).containsExactly("Current version", "Locations");
                    assertThat(module.getItems().get().getFirst()).isEqualTo(InfoItem.of("Current version", "2"));
                    assertThat(rows(module, 0)).extracting(row -> row.getCells().get(3).text()).containsOnly("Success");
                    assertThat(rows(module, 1)).extracting(row -> row.getCells().get(2).text()).containsOnly("Success");
                });
    }

    /**
     * When the database has an applied migration that the application doesn't have, for
     * example after moving to a branch without it, the database is not reported as up to date.
     */
    @Test
    void migrationThatTheApplicationDoesNotHaveIsOutOfSync() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    Flyway.configure().dataSource(context.getBean(DataSource.class))
                            .locations("classpath:db/flyway-tests", "classpath:db/flyway-tests-ahead").load().migrate();
                    DevUiModule module = context.getBean(DevUiModule.class);
                    List<TableRow> rows = rows(module, 0);

                    assertThat(module.getStatus().get()).isEqualTo(Status.warning("Out of sync"));
                    assertThat(module.getItems().get().getFirst()).isEqualTo(InfoItem.of("Current version", "3"));
                    assertThat(module.getItems().get()).noneMatch(ActionItem.class::isInstance);
                    assertThat(rows).extracting(row -> row.getCells().get(3).text()).containsExactly("Success", "Success", "Future");
                    assertThat(rows.getLast().getCells().get(3)).isEqualTo(TableCell.status(Status.warning("Future")));
                });
    }

    /**
     * A migration that failed is reported before anything else, since the database needs
     * fixing before the application can migrate it again.
     */
    @Test
    void migrationThatFailedIsReported() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    Flyway failing = Flyway.configure().dataSource(context.getBean(DataSource.class))
                            .locations("classpath:db/flyway-tests", "classpath:db/flyway-tests-failing").load();
                    assertThatExceptionOfType(FlywayException.class).isThrownBy(failing::migrate);
                    DevUiModule module = context.getBean(DevUiModule.class);

                    assertThat(module.getStatus().get()).isEqualTo(Status.error("Failed"));
                    assertThat(rows(module, 0).getLast().getCells().get(3).text()).contains("Failed");
                });
    }

    /**
     * Each call to Flyway queries the database and writes to the application log, so the
     * card and its pages share one result.
     */
    @Test
    void flywayIsAskedOnceForTheCardAndItsPages() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    AtomicInteger asked = new AtomicInteger();
                    Flyway flyway = new Flyway(context.getBean(Flyway.class).getConfiguration()) {

                        @Override
                        public MigrationInfoService info() {
                            asked.incrementAndGet();
                            return super.info();
                        }

                    };
                    FlywayMigrations migrations = new FlywayMigrations(() -> Map.of("flyway", flyway));

                    migrations.status();
                    migrations.items();
                    migrations.versionedCount();
                    migrations.repeatableCount();

                    assertThat(asked).hasValue(1);
                });
    }

    /**
     * Flyway doesn't clean a database unless the application allows it, so the Clean action
     * is not available either, and is refused if requested anyway.
     */
    @Test
    void cleaningIsNotOfferedUnlessTheApplicationAllowsIt() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);

                    assertThat(module.getItems().get()).noneMatch(ActionItem.class::isInstance);
                    assertThatIllegalStateException().isThrownBy(() -> module.getActions().get("clean").run())
                            .withMessage("Flyway is not allowed to clean the database: spring.flyway.clean-disabled is true");
                    assertThat(module.getStatus().get()).isEqualTo(Status.success("Up to date"));
                });
    }

    /**
     * Cleaning asks the developer to confirm first. It leaves the database empty, so every
     * migration is pending again, and the Migrate action is available.
     */
    @Test
    void databaseIsCleanedWhenTheApplicationAllowsIt() {
        contextRunner
                .withPropertyValues("spring.flyway.clean-disabled=false")
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getItems().get()).filteredOn(ActionItem.class::isInstance).singleElement()
                            .isEqualTo(ActionItem.builder().label("Clean").action("clean").icon("trash-2").message("The database was cleaned")
                                    .confirmation("Clean the database?",
                                            "This drops everything in the schemas Flyway manages: tables, views, and their data. It cannot be undone.")
                                    .build());

                    module.getActions().get("clean").run();

                    assertThat(module.getStatus().get()).isEqualTo(Status.warning("3 pending"));
                    assertThat(module.getItems().get()).filteredOn(ActionItem.class::isInstance).extracting(CardItem::getLabel)
                            .containsExactly("Migrate", "Clean");
                });
    }

    /**
     * When Flyway creates the schema itself, it records that next to the migrations, without
     * a version. That entry is not a migration of the application, and not a repeatable one.
     */
    @Test
    void whatFlywayWritesForItselfIsNotListedAsAMigration() {
        contextRunner
                .withPropertyValues("spring.flyway.schemas=shop_notes")
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);

                    assertThat(context.getBean(Flyway.class).info().all()).extracting(info -> info.getType().name()).contains("SCHEMA");
                    assertThat(module.getPages().get(0).count().get()).isEqualTo(2);
                    assertThat(module.getPages().get(1).count().get()).isEqualTo(1);
                    assertThat(rows(module, 1)).extracting(row -> texts(row).get(0)).containsExactly("note titles");
                    assertThat(module.getStatus().get()).isEqualTo(Status.success("Up to date"));
                });
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedToAnApplicationWithoutFlyway() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(DataSourceAutoConfiguration.class, FlywayDevUiModuleAutoConfiguration.class))
                .withPropertyValues("spring.datasource.generate-unique-name=true")
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    private static List<TableRow> rows(DevUiModule module, int page) {
        return ((TablePage) module.getPages().get(page).page()).getRows().get();
    }

    private static List<String> texts(TableRow row) {
        return row.getCells().stream().map(TableCell::text).toList();
    }

    private static List<String> detail(TableRow row, String label) {
        return row.getDetails().stream().filter(item -> item.getLabel().equals(label)).map(InfoItem::getValues).findFirst().orElseThrow();
    }

}
