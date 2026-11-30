package io.arconia.dev.ui.modules.health;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.health.actuate.endpoint.StatusAggregator;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.StatusLevel;
import io.arconia.dev.ui.modules.health.HealthComponents.Component;

/**
 * What the card of the Health module shows: whether the application as a whole is healthy, how
 * many of its parts are, and which ones are not.
 * <p>
 * Getting that means running every health check of the application, and one of them can take
 * long, for example when it waits for a server that doesn't answer. The Dev UI gives the card
 * of a module a limited time and shows on the card when it takes longer, so nothing here waits
 * or gives up. The status and the items of the card are requested one after the other. The
 * checks run once for both, and again the next time the card is loaded.
 */
final class HealthSummary {

    /**
     * How long the results of the health checks are kept before the checks run again.
     */
    private static final Duration KEPT_FOR = Duration.ofSeconds(2);

    /**
     * The label of the health checks summary on the card. It differs from the title of the
     * components page, which is listed right below it on the card.
     */
    private static final String CHECKS = "Health checks";

    private final HealthComponents components;

    private final StatusAggregator statusAggregator;

    /**
     * Guards the results of the health checks, so that the checks run for one page load at a
     * time and the others share the results. While a check hangs, later page loads wait for it
     * instead of each starting the checks again. A lock, rather than {@code synchronized},
     * doesn't pin a virtual thread to its carrier on Java 21.
     */
    private final ReentrantLock lock = new ReentrantLock();

    private @Nullable Checked checked;

    HealthSummary(HealthComponents components, StatusAggregator statusAggregator) {
        this.components = components;
        this.statusAggregator = statusAggregator;
    }

    /**
     * The status of the application as a whole, as Spring Boot computes it for the health
     * endpoint: the worst status among its parts, in the order the application defines.
     */
    Status status() {
        Set<org.springframework.boot.health.contributor.Status> statuses = new LinkedHashSet<>();
        checked().forEach(component -> statuses.add(component.health()));
        return HealthComponents.status(this.statusAggregator.getAggregateStatus(statuses));
    }

    /**
     * How many parts of the application have each status, and which ones have a problem. When
     * every part is up, or there are no parts, the status of the card is enough and the card
     * adds nothing to it.
     */
    List<CardItem> items() {
        List<Component> checked = checked();
        Map<String, Integer> numbers = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        for (Component component : checked) {
            Status status = HealthComponents.status(component.health());
            numbers.merge(status.text().toLowerCase(Locale.ROOT), 1, Integer::sum);
            if (status.level() == StatusLevel.ERROR || status.level() == StatusLevel.WARNING) {
                problems.add(component.name());
            }
        }
        if (checked.stream().allMatch(component -> org.springframework.boot.health.contributor.Status.UP.equals(component.health()))) {
            return List.of();
        }
        List<CardItem> items = new ArrayList<>();
        items.add(InfoItem.of(CHECKS,
                String.join(", ", numbers.entrySet().stream().map(number -> number.getValue() + " " + number.getKey()).toList())));
        if (!problems.isEmpty()) {
            items.add(InfoItem.builder().label("Not working").values(problems).icon("triangle-alert").build());
        }
        return items;
    }

    private List<Component> checked() {
        this.lock.lock();
        try {
            Checked kept = this.checked;
            if (kept != null && Duration.between(kept.at(), Instant.now()).compareTo(KEPT_FOR) < 0) {
                return kept.components();
            }
            List<Component> components = this.components.check();
            this.checked = new Checked(components, Instant.now());
            return components;
        } finally {
            this.lock.unlock();
        }
    }

    /**
     * The results of the health checks, with the time they were collected.
     */
    private record Checked(List<Component> components, Instant at) {
    }

}
