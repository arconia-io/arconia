package io.arconia.dev.ui.server.pages;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggerConfiguration;
import org.springframework.boot.logging.LoggerConfiguration.ConfigurationScope;
import org.springframework.boot.logging.LoggerConfiguration.LevelConfiguration;
import org.springframework.boot.logging.LoggerGroup;
import org.springframework.boot.logging.LoggerGroups;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Internal;
import io.arconia.dev.ui.api.DevUiSection;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The Dev UI page that shows the loggers of the application and the Spring Boot logger
 * groups, each with its level, and lets the developer change that level.
 * <p>
 * A level is changed the same way the {@code loggers} endpoint of Spring Boot Actuator does
 * it: in the logging system of the running application. Nothing is written to the
 * configuration, so the change lasts until the application restarts.
 */
@Internal
public final class LoggersPage {

    /**
     * Shown as the configured level of a logger that has no level of its own. Such a logger
     * uses the level of the closest parent logger that has one.
     */
    static final String INHERITED = "Inherited";

    /**
     * Shown as the configured level of a group that has none. A group has no level to
     * inherit: it only passes the level it is given on to its loggers.
     */
    static final String NOT_SET = "Not set";

    private static final String LEVEL_ACTION = "level";

    private static final Logger logger = LoggerFactory.getLogger(LoggersPage.class);

    private LoggersPage() {}

    /**
     * Creates the page for the given logging system and the logger groups of the application.
     */
    public static TablePage create(LoggingSystem loggingSystem, LoggerGroups loggerGroups) {
        Assert.notNull(loggingSystem, "loggingSystem cannot be null");
        Assert.notNull(loggerGroups, "loggerGroups cannot be null");
        return TablePage.builder()
                .id("loggers")
                .title("Loggers")
                .icon("logs")
                .section(DevUiSection.CONFIGURATION)
                .order(-80)
                .columns("Logger", "Effective level", "Configured level")
                .filterColumn("Effective level")
                .rows(() -> rows(loggingSystem, loggerGroups))
                .action(LEVEL_ACTION, (name, level) -> configureLevel(loggingSystem, loggerGroups, name, level))
                .build();
    }

    /**
     * The groups come first, followed by the loggers in the order the logging system returns
     * them. When a group and a logger have the same name, the name refers to the group, as it
     * does when a level is configured, so the logger is left out.
     */
    private static List<TableRow> rows(LoggingSystem loggingSystem, LoggerGroups loggerGroups) {
        List<String> levels = levels(loggingSystem);
        List<String> levelsOrInherited = withFirst(INHERITED, levels);
        List<String> levelsOrNotSet = withFirst(NOT_SET, levels);
        List<TableRow> rows = new ArrayList<>();
        Set<String> groups = new HashSet<>();
        for (LoggerGroup group : loggerGroups) {
            if (!group.hasMembers()) {
                continue;
            }
            groups.add(group.getName());
            LogLevel configuredLevel = group.getConfiguredLevel();
            rows.add(TableRow.builder()
                    .id(group.getName())
                    .cells(List.of(TableCell.text(group.getName()), TableCell.text(""),
                            choice((configuredLevel != null) ? configuredLevel.name() : NOT_SET, levelsOrNotSet)))
                    .details(List.of(InfoItem.code("Group of", group.getMembers())))
                    .build());
        }
        for (LoggerConfiguration configuration : loggingSystem.getLoggerConfigurations()) {
            String name = configuration.getName();
            if (groups.contains(name)) {
                continue;
            }
            LevelConfiguration configuredLevel = configuration.getLevelConfiguration(ConfigurationScope.DIRECT);
            LevelConfiguration effectiveLevel = configuration.getLevelConfiguration(ConfigurationScope.INHERITED);
            rows.add(TableRow.builder()
                    .id(name)
                    .cells(List.of(TableCell.text(name), TableCell.text((effectiveLevel != null) ? effectiveLevel.getName() : ""),
                            choice((configuredLevel != null) ? configuredLevel.getName() : INHERITED,
                                    isRoot(name) ? levels : levelsOrInherited)))
                    .build());
        }
        return rows;
    }

    /**
     * The cell for choosing the level of a logger. A logging system can define its own
     * levels, so if the selected level is not among the supported ones, it is added to the
     * options of that logger.
     */
    private static TableCell choice(String selected, List<String> options) {
        return TableCell.choice(LEVEL_ACTION, selected, options.contains(selected) ? options : withFirst(selected, options));
    }

    /**
     * Configures the level of a group or of a logger. It must be one that the page shows.
     * The name comes from a request, and an unknown name must not create a new logger.
     */
    private static void configureLevel(LoggingSystem loggingSystem, LoggerGroups loggerGroups, String name, String levelName) {
        LogLevel level = (INHERITED.equals(levelName) || NOT_SET.equals(levelName)) ? null : level(loggingSystem, levelName);
        LoggerGroup group = loggerGroups.get(name);
        if (group != null && group.hasMembers()) {
            group.configureLogLevel(level, loggingSystem::setLogLevel);
            logger.info("The level of the logger group '{}' is now {} (requested from the Dev UI)", group.getName(), described(level));
            return;
        }
        LoggerConfiguration configuration = loggingSystem.getLoggerConfiguration(name);
        if (configuration == null) {
            throw new IllegalArgumentException("The application has no logger '%s'".formatted(name));
        }
        if (level == null && isRoot(configuration.getName())) {
            throw new IllegalArgumentException("The root logger has no logger to inherit a level from");
        }
        loggingSystem.setLogLevel(configuration.getName(), level);
        logger.info("The level of the logger '{}' is now {} (requested from the Dev UI)", configuration.getName(), described(level));
    }

    private static LogLevel level(LoggingSystem loggingSystem, String name) {
        return loggingSystem.getSupportedLogLevels().stream()
                .filter(level -> level.name().equals(name))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("'%s' is not a level the logging system supports".formatted(name)));
    }

    /**
     * The levels the logging system supports, starting with the least verbose.
     */
    private static List<String> levels(LoggingSystem loggingSystem) {
        return new TreeSet<>(loggingSystem.getSupportedLogLevels()).descendingSet().stream().map(LogLevel::name).toList();
    }

    private static List<String> withFirst(String first, List<String> others) {
        List<String> all = new ArrayList<>(others.size() + 1);
        all.add(first);
        all.addAll(others);
        return List.copyOf(all);
    }

    private static boolean isRoot(String name) {
        return LoggingSystem.ROOT_LOGGER_NAME.equals(name);
    }

    private static String described(@Nullable LogLevel level) {
        return (level != null) ? level.name() : "inherited";
    }

}
