package io.arconia.dev.ui.modules.health;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.health.contributor.CompositeHealthContributor;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthContributors;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;
import org.springframework.util.Assert;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.StatusLevel;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The parts of the application whose health is checked, and the page of the Health module that
 * lists them, each with its status and a summary of what its health check reports. A composite
 * health contributor, such as the one for several data sources, gets a row for each of its
 * parts.
 * <p>
 * Every health check runs each time the page is shown, as with the health endpoint of Spring
 * Boot Actuator, so the page takes as long as the slowest check.
 */
final class HealthComponents {

    /**
     * The Spring Boot health contributors that the page knows by name, with the display name of
     * each one.
     */
    private static final Map<String, String> KNOWN = Map.ofEntries(
            Map.entry("db", "Database"),
            Map.entry("diskSpace", "Disk space"),
            Map.entry("ping", "Ping"),
            Map.entry("ssl", "SSL certificates"),
            Map.entry("livenessState", "Liveness"),
            Map.entry("readinessState", "Readiness"),
            Map.entry("mail", "Mail"),
            Map.entry("redis", "Redis"),
            Map.entry("mongo", "MongoDB"),
            Map.entry("rabbit", "RabbitMQ"),
            Map.entry("elasticsearch", "Elasticsearch"));

    private static final String DISK_SPACE = "diskSpace";

    /**
     * The disk space details that are byte counts.
     */
    private static final Set<String> DISK_SPACE_SIZES = Set.of("total", "free", "threshold");

    private static final String ERROR = "error";

    /**
     * How many details the table shows for a component. All of them are in the details of its
     * row.
     */
    private static final int SUMMARIZED_DETAILS = 2;

    /**
     * The components with a problem come first, then the ones with an unknown status.
     */
    private static final List<StatusLevel> LEVEL_ORDER = List.of(StatusLevel.ERROR, StatusLevel.WARNING, StatusLevel.NEUTRAL,
            StatusLevel.SUCCESS);

    private static final Logger logger = LoggerFactory.getLogger(HealthComponents.class);

    private final HealthContributors contributors;

    HealthComponents(HealthContributors contributors) {
        Assert.notNull(contributors, "contributors cannot be null");
        this.contributors = contributors;
    }

    TablePage page() {
        return TablePage.builder()
                .id("components")
                .title("Components")
                .icon("heart-pulse")
                .columns("Component", "Status", "Summary")
                .filterColumn("Status")
                .rows(this::rows)
                .build();
    }

    /**
     * How many components there are, without running any health check.
     */
    int count() {
        return count(this.contributors);
    }

    private static int count(HealthContributors contributors) {
        return contributors.stream()
                .mapToInt(entry -> (entry.contributor() instanceof CompositeHealthContributor composite) ? count(composite) : 1)
                .sum();
    }

    /**
     * Runs every health check and returns what each one found. The components with a problem
     * come first.
     */
    List<Component> check() {
        List<Component> components = new ArrayList<>();
        this.contributors.stream().forEach(entry -> {
            String title = KNOWN.getOrDefault(entry.name(), words(entry.name()));
            switch (entry.contributor()) {
                case HealthIndicator indicator -> components.add(component(entry.name(), title, entry.name(), indicator));
                case CompositeHealthContributor composite -> addMembers(entry.name(), title, entry.name(), composite, components);
            }
        });
        components.sort(Comparator.comparingInt((Component component) -> LEVEL_ORDER.indexOf(status(component.health()).level()))
                .thenComparing(Component::name, String.CASE_INSENSITIVE_ORDER));
        return components;
    }

    /**
     * Adds a component for each health indicator of a composite contributor, at any depth,
     * named with its path.
     */
    private static void addMembers(String id, String name, String kind, HealthContributors members, List<Component> components) {
        members.stream().forEach(member -> {
            String memberId = id + "/" + member.name();
            String memberName = name + " / " + member.name();
            switch (member.contributor()) {
                case HealthIndicator indicator -> components.add(component(memberId, memberName, kind, indicator));
                case CompositeHealthContributor composite -> addMembers(memberId, memberName, kind, composite, components);
            }
        });
    }

    /**
     * Runs a health indicator. One that fails is reported as down, with the reason, as the
     * health endpoint of Spring Boot Actuator does. One that returns nothing is reported as
     * unknown.
     */
    private static Component component(String id, String name, String kind, HealthIndicator indicator) {
        Health health;
        try {
            health = indicator.health(true);
        } catch (RuntimeException | LinkageError ex) {
            logger.warn("The health indicator '{}' failed", id, ex);
            health = Health.down().withDetail(ERROR, (ex.getMessage() != null) ? ex.getMessage() : ex.getClass().getName()).build();
        }
        return new Component(id, name, kind, (health != null) ? health.getStatus() : Status.UNKNOWN,
                (health != null) ? health.getDetails() : Map.of());
    }

    private List<TableRow> rows() {
        return check().stream()
                .map(component -> TableRow.builder()
                        .id(component.id())
                        .cells(List.of(TableCell.text(component.name()), TableCell.status(status(component.health())),
                                TableCell.text(summary(component))))
                        .details(details(component))
                        .build())
                .toList();
    }

    /**
     * The summary the table shows for a component: why it failed, how much disk space is left,
     * or else the first details of its health check, skipping empty ones.
     */
    private static String summary(Component component) {
        Map<String, Object> details = component.details();
        if (details.containsKey(ERROR)) {
            return text(details.get(ERROR));
        }
        if (component.kind().equals(DISK_SPACE) && details.get("free") instanceof Number free && details.get("total") instanceof Number total) {
            return "%s free of %s".formatted(size(free.longValue()), size(total.longValue()));
        }
        return details.entrySet().stream()
                .filter(detail -> !values(detail.getValue()).isEmpty())
                .limit(SUMMARIZED_DETAILS)
                .map(detail -> words(detail.getKey()) + ": " + String.join(", ", values(detail.getValue())))
                .collect(Collectors.joining(" · "));
    }

    private static List<InfoItem> details(Component component) {
        List<InfoItem> details = new ArrayList<>();
        details.add(InfoItem.code("Health check", component.id()));
        component.details().forEach((key, value) -> {
            boolean size = component.kind().equals(DISK_SPACE) && DISK_SPACE_SIZES.contains(key) && value instanceof Number;
            details.add(InfoItem.of(words(key), size ? List.of(size(((Number) value).longValue())) : values(value)));
        });
        return details;
    }

    /**
     * The content of a detail, as the values of an item. Each element of a collection and each
     * entry of a map becomes a separate value.
     */
    private static List<String> values(@Nullable Object value) {
        return switch (value) {
            case Collection<?> collection -> collection.stream().map(HealthComponents::text).toList();
            case Map<?, ?> map -> map.entrySet().stream().map(entry -> entry.getKey() + ": " + text(entry.getValue())).toList();
            case null, default -> List.of(text(value));
        };
    }

    private static String text(@Nullable Object value) {
        return String.valueOf(value);
    }

    /**
     * A byte count in the most readable unit.
     */
    static String size(long bytes) {
        String[] units = { "B", "KB", "MB", "GB", "TB", "PB" };
        double size = bytes;
        int unit = 0;
        while (size >= 1024 && unit < units.length - 1) {
            size /= 1024;
            unit++;
        }
        return (unit == 0) ? bytes + " B" : String.format(Locale.ROOT, "%.1f %s", size, units[unit]);
    }

    /**
     * A Spring Boot status as the Dev UI shows it: its text and its level.
     */
    static io.arconia.dev.ui.api.Status status(Status status) {
        if (Status.UP.equals(status)) {
            return io.arconia.dev.ui.api.Status.success("Up");
        }
        if (Status.DOWN.equals(status)) {
            return io.arconia.dev.ui.api.Status.error("Down");
        }
        if (Status.OUT_OF_SERVICE.equals(status)) {
            return io.arconia.dev.ui.api.Status.warning("Out of service");
        }
        if (Status.UNKNOWN.equals(status)) {
            return io.arconia.dev.ui.api.Status.neutral("Unknown");
        }
        return io.arconia.dev.ui.api.Status.neutral(status.getCode());
    }

    /**
     * Turns a camel-case name, such as {@code validationQuery}, into words: {@code Validation
     * query}. Consecutive capitals are an abbreviation and stay as they are. A name in any
     * other form is left unchanged.
     */
    static String words(String name) {
        if (name.isEmpty() || !Character.isLowerCase(name.charAt(0)) || !name.chars().allMatch(Character::isLetterOrDigit)) {
            return name;
        }
        StringBuilder words = new StringBuilder(name.length() + 4);
        for (int index = 0; index < name.length(); index++) {
            char character = name.charAt(index);
            if (index == 0) {
                words.append(Character.toUpperCase(character));
            } else if (Character.isUpperCase(character) && !Character.isUpperCase(name.charAt(index - 1))) {
                boolean abbreviation = index + 1 < name.length() && Character.isUpperCase(name.charAt(index + 1));
                words.append(' ').append(abbreviation ? character : Character.toLowerCase(character));
            } else {
                words.append(character);
            }
        }
        return words.toString();
    }

    /**
     * A part of the application and what its health check found.
     *
     * @param id the name of its health check, with its path when it is part of a composite
     * @param name its display name on the page
     * @param kind the name of the health contributor it is or belongs to
     * @param health its status
     * @param details what its health check reports about it
     */
    record Component(String id, String name, String kind, Status health, Map<String, Object> details) {}

}
