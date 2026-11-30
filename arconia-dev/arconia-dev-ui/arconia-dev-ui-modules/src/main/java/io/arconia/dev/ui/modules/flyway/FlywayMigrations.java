package io.arconia.dev.ui.modules.flyway;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.Location;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationInfoService;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.extensibility.MigrationType;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.arconia.dev.ui.api.ActionItem;
import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.StatusLevel;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The database migrations that Flyway knows for the application: the ones it applied and the
 * ones it found but has not applied yet. This is what the {@code flyway} endpoint of Spring
 * Boot Actuator reports, obtained from Flyway the same way, whether or not the application has
 * that endpoint.
 * <p>
 * Flyway queries the database for the applied migrations on every call. The card and its pages
 * are loaded together, so the result is cached briefly and shared between them.
 */
final class FlywayMigrations {

    static final String VERSIONED = "Versioned";

    static final String MIGRATE_ACTION = "migrate";

    static final String CLEAN_ACTION = "clean";

    private static final Logger logger = LoggerFactory.getLogger(FlywayMigrations.class);

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    /**
     * How long the result from Flyway is cached before Flyway is called again.
     */
    private static final Duration KEPT_FOR = Duration.ofSeconds(2);

    private static final String NO_VERSION = "None";

    private final Supplier<Map<String, Flyway>> flyways;

    /**
     * Guards the cached result. Flyway is called by one page load at a time, and the others
     * share its result. Dropping the result waits for a call in progress, so a result from
     * before a change to the database is never kept after it. A lock, rather than {@code
     * synchronized}, doesn't pin a virtual thread to its carrier on Java 21.
     */
    private final ReentrantLock lock = new ReentrantLock();

    private @Nullable Answer answer;

    /**
     * Creates the migrations for the given Flyway instances, by bean name.
     */
    FlywayMigrations(Supplier<Map<String, Flyway>> flyways) {
        this.flyways = flyways;
    }

    /**
     * The migrations with a version, which form a sequence: Flyway applies each one once, in
     * version order.
     */
    TablePage versionedPage() {
        return TablePage.builder()
                .id("versioned-migrations")
                .title("Versioned migrations")
                .icon("list-ordered")
                .columns("Version", "Description", "Type", "State", "Installed on")
                .rows(() -> rows(false))
                .build();
    }

    /**
     * The migrations without a version, which are not part of the sequence: Flyway applies them
     * after the versioned ones, and again whenever they change.
     */
    TablePage repeatablePage() {
        return TablePage.builder()
                .id("repeatable-migrations")
                .title("Repeatable migrations")
                .icon("repeat")
                .columns("Description", "Type", "State", "Last applied")
                .rows(() -> rows(true))
                .build();
    }

    int versionedCount() {
        return (int) all().stream().filter(migration -> !migration.info().isRepeatable()).count();
    }

    int repeatableCount() {
        return (int) all().stream().filter(migration -> migration.info().isRepeatable()).count();
    }

    /**
     * Whether the database is in the state the application expects. A failed migration comes
     * first, then the migrations that Flyway would apply on migrate, then the ones where the
     * database and the application disagree, which migrating doesn't fix.
     */
    Status status() {
        List<Migration> migrations = all();
        if (migrations.stream().anyMatch(migration -> migration.info().getState().isFailed())) {
            return Status.error("Failed");
        }
        long pending = pending();
        if (pending > 0) {
            return Status.warning(pending + " pending");
        }
        if (migrations.stream().anyMatch(migration -> isOutOfSync(migration.info().getState()))) {
            return Status.warning("Out of sync");
        }
        return Status.success("Up to date");
    }

    private long pending() {
        return all().stream().filter(migration -> isPending(migration.info().getState())).count();
    }

    /**
     * Applies the pending migrations and nothing else. A custom migration strategy of the
     * application only applies at startup. The cached result is dropped, so that the card shows
     * the current state of the database.
     */
    void migrate() {
        try {
            new TreeMap<>(this.flyways.get()).values().forEach(Flyway::migrate);
        } finally {
            forget();
        }
        logger.info("The pending migrations were applied with Flyway (requested from the Dev UI)");
    }

    /**
     * The current version of the database, which is none before the first migration, the
     * locations where Flyway looks for migrations, a button to apply the pending ones, and a
     * button to clean the database when the application allows it.
     */
    List<CardItem> items() {
        List<CardItem> items = new ArrayList<>();
        Map<String, Flyway> flyways = new TreeMap<>(this.flyways.get());
        Map<String, String> currentVersions = answer().currentVersions();
        flyways.forEach((name, flyway) -> {
            String suffix = (flyways.size() == 1) ? "" : " of " + name;
            items.add(InfoItem.builder().label("Current version" + suffix).value(currentVersions.getOrDefault(name, NO_VERSION)).build());
            items.add(InfoItem.code("Locations" + suffix,
                    Arrays.stream(flyway.getConfiguration().getLocations()).map(Location::getDescriptor).toList()));
        });
        // Migrate is offered when there is something to apply.
        if (pending() > 0) {
            items.add(ActionItem.builder().label("Migrate").action(MIGRATE_ACTION).icon("play")
                    .message("The pending migrations were applied").build());
        }
        // Clean is offered only when the application explicitly allows Flyway to clean, and
        // only after the developer confirms.
        if (flyways.values().stream().anyMatch(FlywayMigrations::canClean)) {
            items.add(ActionItem.builder().label("Clean").action(CLEAN_ACTION).icon("trash-2")
                    .message("The database was cleaned")
                    .confirmation("Clean the database?",
                            "This drops everything in the schemas Flyway manages: tables, views, and their data. It cannot be undone.")
                    .build());
        }
        return items;
    }

    /**
     * The migrations of one of the two kinds, in the order Flyway returns them, which is the
     * order they are applied in. A versioned one shows its version first, as a badge, which
     * keeps that column narrow and leaves room for the description.
     */
    private List<TableRow> rows(boolean repeatable) {
        List<Migration> migrations = all();
        boolean several = migrations.stream().map(Migration::flyway).distinct().count() > 1;
        List<TableRow> rows = new ArrayList<>();
        for (Migration migration : migrations) {
            MigrationInfo info = migration.info();
            if (info.isRepeatable() != repeatable) {
                continue;
            }
            List<InfoItem> details = new ArrayList<>();
            details.add(InfoItem.code("Script", info.getScript()));
            if (info.getPhysicalLocation() != null && !info.getPhysicalLocation().isBlank()) {
                details.add(InfoItem.code("Location", info.getPhysicalLocation()));
            }
            if (!repeatable && !VERSIONED.equals(category(info))) {
                details.add(InfoItem.of("Category", category(info)));
            }
            if (info.getChecksum() != null) {
                details.add(InfoItem.code("Checksum", String.valueOf(info.getChecksum())));
            }
            if (info.getInstalledBy() != null && !info.getInstalledBy().isBlank()) {
                details.add(InfoItem.code("Installed by", info.getInstalledBy()));
            }
            if (info.getExecutionTime() != null) {
                details.add(InfoItem.of("Execution time", info.getExecutionTime() + " ms"));
            }
            if (several) {
                details.add(InfoItem.code("Flyway", migration.flyway()));
            }
            List<TableCell> cells = new ArrayList<>();
            if (!repeatable) {
                cells.add((info.getVersion() != null) ? TableCell.badge(info.getVersion().getVersion()) : TableCell.text(""));
            }
            cells.add(TableCell.text(info.getDescription()));
            cells.add(TableCell.text(type(info.getType())));
            cells.add(TableCell.status(state(info.getState())));
            cells.add(TableCell.text((info.getInstalledOn() != null) ? TIME_FORMAT.format(info.getInstalledOn().toInstant()) : ""));
            rows.add(TableRow.builder()
                    .id((several ? migration.flyway() + " " : "") + rows.size() + " " + info.getScript())
                    .cells(cells)
                    .details(details)
                    .build());
        }
        return rows;
    }

    private List<Migration> all() {
        return answer().migrations();
    }

    /**
     * What Flyway reports about the migrations, fetched once per instance for everything the
     * card and its pages show. Every call makes Flyway query the database and write to the
     * application log.
     */
    private Answer answer() {
        this.lock.lock();
        try {
            return currentAnswer();
        } finally {
            this.lock.unlock();
        }
    }

    private Answer currentAnswer() {
        Answer kept = this.answer;
        if (kept != null && Duration.between(kept.at(), Instant.now()).compareTo(KEPT_FOR) < 0) {
            return kept;
        }
        List<Migration> migrations = new ArrayList<>();
        Map<String, String> currentVersions = new HashMap<>();
        new TreeMap<>(this.flyways.get()).forEach((name, flyway) -> {
            MigrationInfoService service = flyway.info();
            MigrationInfo current = service.current();
            currentVersions.put(name, (current != null && current.getVersion() != null) ? current.getVersion().getVersion() : NO_VERSION);
            for (MigrationInfo info : service.all()) {
                if (!isBookkeeping(info)) {
                    migrations.add(new Migration(name, info));
                }
            }
        });
        Answer answer = new Answer(Instant.now(), List.copyOf(migrations), Map.copyOf(currentVersions));
        this.answer = answer;
        return answer;
    }

    /**
     * Drops everything in the schemas Flyway manages, so that the database starts from scratch.
     * Flyway refuses unless the application allows it, so only the instances that allow it are
     * cleaned.
     */
    void clean() {
        List<Flyway> allowed = new TreeMap<>(this.flyways.get()).values().stream().filter(FlywayMigrations::canClean).toList();
        if (allowed.isEmpty()) {
            throw new IllegalStateException("Flyway is not allowed to clean the database: spring.flyway.clean-disabled is true");
        }
        try {
            allowed.forEach(Flyway::clean);
        } finally {
            forget();
        }
        logger.info("The database was cleaned with Flyway (requested from the Dev UI)");
    }

    private static boolean canClean(Flyway flyway) {
        return !flyway.getConfiguration().isCleanDisabled();
    }

    /**
     * Whether an entry is one Flyway writes for itself and not a migration of the application,
     * such as the note that it created the schema. Such an entry has no version, which is
     * otherwise how a repeatable migration is recognized, so it is left out. A baseline is also
     * written by Flyway, but it has a version and a place in the sequence.
     */
    private static boolean isBookkeeping(MigrationInfo info) {
        MigrationType type = info.getType();
        return info.getVersion() == null && type != null && type.isSynthetic();
    }

    /**
     * Drops the cached result, after something changed the migrations of the database.
     */
    void forget() {
        this.lock.lock();
        try {
            this.answer = null;
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * Whether Flyway would apply a migration in the given state on migrate: one not applied
     * yet, or a repeatable one that changed since it was applied.
     */
    private static boolean isPending(MigrationState state) {
        return state == MigrationState.PENDING || state == MigrationState.OUTDATED;
    }

    /**
     * Whether the database and the application disagree about a migration in the given state,
     * as after switching to another branch: one that was applied but the application doesn't
     * have, or one that Flyway skips because a later one was already applied.
     */
    private static boolean isOutOfSync(MigrationState state) {
        return state == MigrationState.FUTURE_SUCCESS || state == MigrationState.MISSING_SUCCESS || state == MigrationState.IGNORED;
    }

    /**
     * The kind of a versioned migration that was not written for the application: the baseline
     * of an existing database, or an undo migration.
     */
    private static String category(MigrationInfo info) {
        MigrationType type = info.getType();
        if (type != null && type.isBaseline()) {
            return "Baseline";
        }
        return (type != null && type.isUndo()) ? "Undo" : VERSIONED;
    }

    /**
     * The language of a migration, in a developer's terms: Flyway calls a migration written in
     * Java a JDBC migration.
     */
    private static String type(@Nullable MigrationType type) {
        if (type == null) {
            return "";
        }
        return switch (type.name()) {
            case "SQL" -> "SQL";
            case "JDBC" -> "Java";
            default -> {
                String name = type.name().replace('_', ' ').toLowerCase(Locale.ROOT);
                yield name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
            }
        };
    }

    private static Status state(MigrationState state) {
        StatusLevel level;
        if (state.isFailed()) {
            level = StatusLevel.ERROR;
        } else if (isPending(state) || isOutOfSync(state)) {
            level = StatusLevel.WARNING;
        } else if (state.isApplied() && state != MigrationState.SUPERSEDED && state != MigrationState.UNDONE && state != MigrationState.DELETED) {
            level = StatusLevel.SUCCESS;
        } else {
            level = StatusLevel.NEUTRAL;
        }
        return new Status(state.getDisplayName(), level);
    }

    private record Migration(String flyway, MigrationInfo info) {
    }

    private record Answer(Instant at, List<Migration> migrations, Map<String, String> currentVersions) {
    }

}
