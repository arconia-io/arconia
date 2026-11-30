package io.arconia.dev.ui.server.pages;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggerConfiguration;
import org.springframework.boot.logging.LoggerGroups;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import io.arconia.dev.ui.api.DevUiSection;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link LoggersPage}.
 */
@ExtendWith(OutputCaptureExtension.class)
class LoggersPageTests {

    private static final String PARENT = "io.arconia.test.loggers";

    private static final String LOGGER = PARENT + ".Catalog";

    private static final String OTHER_LOGGER = PARENT + ".Orders";

    private static final List<String> LEVELS = List.of("OFF", "ERROR", "WARN", "INFO", "DEBUG", "TRACE");

    private static final List<String> LEVELS_OR_INHERITED = List.of("Inherited", "OFF", "ERROR", "WARN", "INFO", "DEBUG", "TRACE");

    private static final List<String> LEVELS_OR_NOT_SET = List.of("Not set", "OFF", "ERROR", "WARN", "INFO", "DEBUG", "TRACE");

    private final LoggingSystem loggingSystem = LoggingSystem.get(getClass().getClassLoader());

    private final LoggerGroups loggerGroups = new LoggerGroups();

    private final TablePage page = LoggersPage.create(this.loggingSystem, this.loggerGroups);

    @BeforeEach
    void createLoggers() {
        LoggerFactory.getLogger(LOGGER);
        LoggerFactory.getLogger(OTHER_LOGGER);
        this.loggingSystem.setLogLevel(PARENT, LogLevel.WARN);
    }

    @AfterEach
    void resetLoggers() {
        List.of(PARENT, LOGGER, OTHER_LOGGER).forEach(name -> this.loggingSystem.setLogLevel(name, null));
    }

    @Test
    void pageIsListedWithTheConfiguration() {
        assertThat(this.page.getId()).isEqualTo("loggers");
        assertThat(this.page.getTitle()).isEqualTo("Loggers");
        assertThat(this.page.getIcon()).isEqualTo("logs");
        assertThat(this.page.getSection()).isSameAs(DevUiSection.CONFIGURATION);
        assertThat(this.page.getColumns()).containsExactly("Logger", "Effective level", "Configured level");
        assertThat(this.page.getFilterColumn()).isEqualTo("Effective level");
        assertThat(this.page.getActions()).containsOnlyKeys("level");
    }

    @Nested
    class Rows {

        @Test
        void loggerWithALevelOfItsOwnShowsIt() {
            assertThat(row(PARENT).getCells()).containsExactly(TableCell.text(PARENT), TableCell.text("WARN"),
                    TableCell.choice("level", "WARN", LEVELS_OR_INHERITED));
            assertThat(row(PARENT).getDetails()).isEmpty();
        }

        @Test
        void loggerWithoutALevelOfItsOwnShowsTheOneItInherits() {
            assertThat(row(LOGGER).getCells()).containsExactly(TableCell.text(LOGGER), TableCell.text("WARN"),
                    TableCell.choice("level", "Inherited", LEVELS_OR_INHERITED));
        }

        @Test
        void rootLoggerComesFirstAndCannotInherit() {
            TableRow root = page.getRows().get().getFirst();

            assertThat(root.getId()).isEqualTo("ROOT");
            assertThat(root.getCells().get(2)).isInstanceOfSatisfying(TableCell.Choice.class, choice -> assertThat(choice.options()).isEqualTo(LEVELS));
        }

        @Test
        void groupsComeFirstWithTheirMembers() {
            loggerGroups.putAll(Map.of("shop", List.of(LOGGER, OTHER_LOGGER), "empty", List.of()));

            List<TableRow> rows = page.getRows().get();

            assertThat(rows.getFirst().getId()).isEqualTo("shop");
            assertThat(rows.getFirst().getCells()).containsExactly(TableCell.text("shop"), TableCell.text(""),
                    TableCell.choice("level", "Not set", LEVELS_OR_NOT_SET));
            assertThat(rows.getFirst().getDetails()).containsExactly(
                    InfoItem.builder().label("Group of").values(List.of(LOGGER, OTHER_LOGGER)).code(true).build());
            assertThat(rows.get(1).getId()).isEqualTo("ROOT");
            assertThat(rows).extracting(TableRow::getId).doesNotContain("empty");
        }

        @Test
        void groupShowsTheLevelItWasConfiguredWith() {
            loggerGroups.putAll(Map.of("shop", List.of(LOGGER, OTHER_LOGGER)));
            page.getActions().get("level").perform("shop", "DEBUG");

            assertThat(row("shop").getCells().get(2)).isEqualTo(TableCell.choice("level", "DEBUG", LEVELS_OR_NOT_SET));
        }

        @Test
        void loggerWithTheNameOfAGroupIsLeftOut() {
            loggerGroups.putAll(Map.of(PARENT, List.of(LOGGER)));

            assertThat(page.getRows().get()).extracting(TableRow::getId).containsOnlyOnce(PARENT);
            assertThat(row(PARENT).getDetails()).isNotEmpty();
        }

    }

    @Nested
    class Levels {

        @Test
        void levelOfALoggerIsConfigured(CapturedOutput output) {
            page.getActions().get("level").perform(LOGGER, "DEBUG");

            assertThat(configuration(LOGGER).getConfiguredLevel()).isEqualTo(LogLevel.DEBUG);
            assertThat(configuration(OTHER_LOGGER).getEffectiveLevel()).isEqualTo(LogLevel.WARN);
            assertThat(output).contains("The level of the logger '%s' is now DEBUG (requested from the Dev UI)".formatted(LOGGER));
        }

        @Test
        void loggerInheritsItsLevelAgain(CapturedOutput output) {
            loggingSystem.setLogLevel(LOGGER, LogLevel.TRACE);

            page.getActions().get("level").perform(LOGGER, "Inherited");

            assertThat(configuration(LOGGER).getConfiguredLevel()).isNull();
            assertThat(configuration(LOGGER).getEffectiveLevel()).isEqualTo(LogLevel.WARN);
            assertThat(output).contains("The level of the logger '%s' is now inherited (requested from the Dev UI)".formatted(LOGGER));
        }

        @Test
        void levelOfAGroupIsTakenAwayFromItsMembers() {
            loggerGroups.putAll(Map.of("shop", List.of(LOGGER, OTHER_LOGGER)));
            page.getActions().get("level").perform("shop", "ERROR");

            page.getActions().get("level").perform("shop", "Not set");

            assertThat(configuration(LOGGER).getConfiguredLevel()).isNull();
            assertThat(page.getRows().get().getFirst().getCells().get(2)).isEqualTo(TableCell.choice("level", "Not set", LEVELS_OR_NOT_SET));
        }

        @Test
        void levelOfAGroupIsConfiguredForItsMembers(CapturedOutput output) {
            loggerGroups.putAll(Map.of("shop", List.of(LOGGER, OTHER_LOGGER)));

            page.getActions().get("level").perform("shop", "ERROR");

            assertThat(configuration(LOGGER).getConfiguredLevel()).isEqualTo(LogLevel.ERROR);
            assertThat(configuration(OTHER_LOGGER).getConfiguredLevel()).isEqualTo(LogLevel.ERROR);
            assertThat(output).contains("The level of the logger group 'shop' is now ERROR (requested from the Dev UI)");
        }

        @Test
        void whenTheLoggerDoesNotExistThenItIsNotCreated(CapturedOutput output) {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> page.getActions().get("level").perform("io.arconia.test.loggers.Unknown", "DEBUG"))
                    .withMessage("The application has no logger 'io.arconia.test.loggers.Unknown'");
            assertThat(loggingSystem.getLoggerConfiguration("io.arconia.test.loggers.Unknown")).isNull();
            assertThat(output).doesNotContain("io.arconia.test.loggers.Unknown");
        }

        @Test
        void whenTheLevelIsNotSupportedThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> page.getActions().get("level").perform(LOGGER, "LOUD"))
                    .withMessage("'LOUD' is not a level the logging system supports");
            assertThat(configuration(LOGGER).getConfiguredLevel()).isNull();
        }

        @Test
        void whenTheRootLoggerIsAskedToInheritThenThrow() {
            LogLevel level = configuration("ROOT").getConfiguredLevel();

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> page.getActions().get("level").perform("ROOT", "Inherited"))
                    .withMessage("The root logger has no logger to inherit a level from");
            assertThat(configuration("ROOT").getConfiguredLevel()).isEqualTo(level);
        }

    }

    @Test
    void whenAnArgumentIsNullThenThrow() {
        assertThatIllegalArgumentException().isThrownBy(() -> LoggersPage.create(null, this.loggerGroups))
                .withMessage("loggingSystem cannot be null");
        assertThatIllegalArgumentException().isThrownBy(() -> LoggersPage.create(this.loggingSystem, null))
                .withMessage("loggerGroups cannot be null");
    }

    private TableRow row(String id) {
        return this.page.getRows().get().stream().filter(row -> row.getId().equals(id)).findFirst().orElseThrow();
    }

    private LoggerConfiguration configuration(String name) {
        LoggerConfiguration configuration = this.loggingSystem.getLoggerConfiguration(name);
        assertThat(configuration).isNotNull();
        return configuration;
    }

}
