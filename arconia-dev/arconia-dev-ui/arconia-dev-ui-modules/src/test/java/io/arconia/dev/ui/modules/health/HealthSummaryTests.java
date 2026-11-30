package io.arconia.dev.ui.modules.health;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.health.actuate.endpoint.StatusAggregator;
import org.springframework.boot.health.contributor.CompositeHealthContributor;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthContributor;
import org.springframework.boot.health.contributor.HealthIndicator;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;

import static io.arconia.dev.ui.modules.health.HealthComponentsTests.contributors;
import static io.arconia.dev.ui.modules.health.HealthComponentsTests.indicator;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link HealthSummary}.
 */
class HealthSummaryTests {

    private final Map<String, HealthContributor> contributors = new LinkedHashMap<>();

    private final HealthComponents components = new HealthComponents(contributors(this.contributors));

    @Nested
    class Summary {

        private final HealthSummary summary = new HealthSummary(components, StatusAggregator.getDefault());

        @Test
        void applicationWhosePartsAllWorkIsUp() {
            contributors.put("db", indicator(Health.up().build()));
            contributors.put("ping", indicator(Health.up().build()));

            assertThat(this.summary.status()).isEqualTo(Status.success("Up"));
            // The status of the card is enough.
            assertThat(this.summary.items()).isEmpty();
        }

        @Test
        void applicationWithAPartThatDoesNotWorkIsDownAndTellsWhich() {
            Map<String, HealthContributor> dataSources = new LinkedHashMap<>();
            dataSources.put("orders", indicator(Health.up().build()));
            dataSources.put("archive", indicator(Health.down().build()));
            contributors.put("db", CompositeHealthContributor.fromMap(dataSources));
            contributors.put("redis", indicator(Health.outOfService().build()));
            contributors.put("mail", indicator(Health.unknown().build()));
            contributors.put("ping", indicator(Health.up().build()));

            assertThat(this.summary.status()).isEqualTo(Status.error("Down"));
            assertThat(this.summary.items()).containsExactly(
                    InfoItem.of("Health checks", "1 down, 1 out of service, 1 unknown, 2 up"),
                    InfoItem.builder().label("Not working").values(List.of("Database / archive", "Redis")).icon("triangle-alert").build());
        }

        @Test
        void statusesAreWeighedTheWayTheApplicationDoes() {
            contributors.put("db", indicator(Health.down().build()));
            contributors.put("ping", indicator(Health.up().build()));
            HealthSummary lenient = new HealthSummary(components, StatusAggregator.of("UP", "DOWN"));

            assertThat(lenient.status()).isEqualTo(Status.success("Up"));
        }

        @Test
        void applicationWithoutHealthChecksIsUnknown() {
            assertThat(this.summary.status()).isEqualTo(Status.neutral("Unknown"));
            assertThat(this.summary.items()).isEmpty();
        }

    }

    /**
     * The status and the items of the card are requested one after the other and must agree,
     * so the health checks run once for both.
     */
    @Test
    void statusAndItemsOfACardComeFromTheSameRunOfTheChecks() {
        AtomicInteger runs = new AtomicInteger();
        this.contributors.put("counted", (HealthIndicator) () -> {
            runs.incrementAndGet();
            return Health.up().build();
        });
        HealthSummary summary = new HealthSummary(this.components, StatusAggregator.getDefault());

        summary.status();
        summary.items();

        assertThat(runs).hasValue(1);
    }

}
