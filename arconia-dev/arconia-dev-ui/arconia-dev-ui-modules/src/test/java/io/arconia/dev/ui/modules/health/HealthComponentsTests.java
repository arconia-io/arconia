package io.arconia.dev.ui.modules.health;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.health.contributor.CompositeHealthContributor;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthContributor;
import org.springframework.boot.health.contributor.HealthContributors;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.StatusLevel;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link HealthComponents}.
 */
@ExtendWith(OutputCaptureExtension.class)
class HealthComponentsTests {

    private final Map<String, HealthContributor> contributors = new LinkedHashMap<>();

    private final HealthComponents components = new HealthComponents(contributors(this.contributors));

    private final TablePage page = this.components.page();

    @Test
    void pageListsTheComponentsWithTheirStatus() {
        assertThat(this.page.getId()).isEqualTo("components");
        assertThat(this.page.getTitle()).isEqualTo("Components");
        assertThat(this.page.getColumns()).containsExactly("Component", "Status", "Summary");
        assertThat(this.page.getFilterColumn()).isEqualTo("Status");
        assertThat(this.page.getSection()).isNull();
    }

    @Test
    void applicationWithoutContributorsHasNoRows() {
        assertThat(this.page.getRows().get()).isEmpty();
        assertThat(this.components.count()).isZero();
    }

    @Nested
    class Indicators {

        @Test
        void indicatorIsARowWithItsStatusAndWhatItTells() {
            contributors.put("shopApi", indicator(Health.up().withDetail("validationQuery", "isValid()").withDetail("replicas", 3)
                    .withDetail("region", "eu").build()));

            TableRow row = row("shopApi");

            assertThat(row.getCells()).containsExactly(TableCell.text("Shop api"), TableCell.status(Status.success("Up")),
                    TableCell.text("Validation query: isValid() · Replicas: 3"));
            assertThat(row.getDetails()).containsExactly(
                    InfoItem.builder().label("Health check").value("shopApi").code(true).build(),
                    InfoItem.of("Validation query", "isValid()"), InfoItem.of("Replicas", "3"), InfoItem.of("Region", "eu"));
        }

        @Test
        void indicatorOfSpringBootIsKnownByName() {
            contributors.put("db", indicator(Health.up().withDetail("database", "PostgreSQL").build()));

            assertThat(row("db").getCells().getFirst()).isEqualTo(TableCell.text("Database"));
            assertThat(row("db").getCells().getLast()).isEqualTo(TableCell.text("Database: PostgreSQL"));
        }

        @Test
        void diskSpaceTellsHowMuchRoomIsLeft() {
            contributors.put("diskSpace", indicator(Health.up().withDetail("total", 494384795648L).withDetail("free", 10485760L)
                    .withDetail("threshold", 512L).withDetail("path", "/app/.").withDetail("exists", true).build()));

            TableRow row = row("diskSpace");

            assertThat(row.getCells().getFirst()).isEqualTo(TableCell.text("Disk space"));
            assertThat(row.getCells().getLast()).isEqualTo(TableCell.text("10.0 MB free of 460.4 GB"));
            assertThat(row.getDetails()).contains(InfoItem.of("Total", "460.4 GB"), InfoItem.of("Free", "10.0 MB"),
                    InfoItem.of("Threshold", "512 B"), InfoItem.of("Path", "/app/."), InfoItem.of("Exists", "true"));
        }

        @Test
        void detailThatHoldsSeveralThingsShowsEachOfThem() {
            Map<String, Object> chains = new LinkedHashMap<>();
            chains.put("server", "valid");
            chains.put("client", "expiring");
            contributors.put("certificates", indicator(Health.up().withDetail("aliases", List.of("server", "client")).withDetail("chains", chains).build()));

            assertThat(row("certificates").getDetails()).contains(InfoItem.of("Aliases", List.of("server", "client")),
                    InfoItem.of("Chains", List.of("server: valid", "client: expiring")));
            assertThat(row("certificates").getCells().getLast())
                    .isEqualTo(TableCell.text("Aliases: server, client · Chains: server: valid, client: expiring"));
        }

        @Test
        void detailThatHoldsNothingIsNotToldAtAGlance() {
            contributors.put("ssl", indicator(Health.up().withDetail("expiringChains", List.of()).withDetail("invalidChains", List.of())
                    .withDetail("validChains", List.of("server")).build()));

            assertThat(row("ssl").getCells().getLast()).isEqualTo(TableCell.text("Valid chains: server"));
            assertThat(row("ssl").getDetails()).extracting(InfoItem::getLabel)
                    .containsExactly("Health check", "Expiring chains", "Invalid chains", "Valid chains");
        }

        @ParameterizedTest
        @CsvSource({ "DOWN, Down, ERROR", "OUT_OF_SERVICE, Out of service, WARNING", "UNKNOWN, Unknown, NEUTRAL", "DEGRADED, DEGRADED, NEUTRAL" })
        void statusSaysHowBadItIs(String code, String text, StatusLevel level) {
            contributors.put("shopApi", indicator(Health.status(code).build()));

            assertThat(row("shopApi").getCells().get(1)).isEqualTo(TableCell.status(new Status(text, level)));
        }

        @Test
        void indicatorThatTellsNothingIsUnknown() {
            contributors.put("shopApi", indicator(null));

            assertThat(row("shopApi").getCells()).containsExactly(TableCell.text("Shop api"),
                    TableCell.status(Status.neutral("Unknown")), TableCell.text(""));
        }

        @Test
        void indicatorThatFailsIsDownAndSaysWhy(CapturedOutput output) {
            contributors.put("shopApi", (HealthIndicator) () -> {
                throw new IllegalStateException("connection refused");
            });

            TableRow row = row("shopApi");

            assertThat(row.getCells()).containsExactly(TableCell.text("Shop api"), TableCell.status(Status.error("Down")),
                    TableCell.text("connection refused"));
            assertThat(output).contains("The health indicator 'shopApi' failed").contains("java.lang.IllegalStateException: connection refused");
        }

    }

    @Nested
    class Composites {

        @Test
        void contributorMadeOfSeveralIsARowForEachOfThem() {
            Map<String, HealthContributor> dataSources = new LinkedHashMap<>();
            dataSources.put("orders", indicator(Health.up().withDetail("database", "PostgreSQL").build()));
            dataSources.put("archive", indicator(Health.down().withDetail("error", "connection refused").build()));
            contributors.put("db", CompositeHealthContributor.fromMap(dataSources));

            assertThat(page.getRows().get()).extracting(TableRow::getId).containsExactly("db/archive", "db/orders");
            assertThat(row("db/archive").getCells()).containsExactly(TableCell.text("Database / archive"),
                    TableCell.status(Status.error("Down")), TableCell.text("connection refused"));
            assertThat(row("db/orders").getCells().getFirst()).isEqualTo(TableCell.text("Database / orders"));
            assertThat(components.count()).isEqualTo(2);
        }

        @Test
        void contributorsInsideOthersAreNamedWithTheWayToThem() {
            contributors.put("regions", CompositeHealthContributor.fromMap(Map.of("europe",
                    CompositeHealthContributor.fromMap(Map.of("warehouse", indicator(Health.outOfService().build()))))));

            assertThat(page.getRows().get()).singleElement().satisfies(row -> {
                assertThat(row.getId()).isEqualTo("regions/europe/warehouse");
                assertThat(row.getCells().getFirst()).isEqualTo(TableCell.text("Regions / europe / warehouse"));
            });
        }

        @Test
        void sizesAreReadableForTheDiskSpaceOnly() {
            contributors.put("storage", CompositeHealthContributor.fromMap(Map.of("cache", indicator(Health.up().withDetail("free", 2048L).build()))));

            assertThat(row("storage/cache").getDetails()).contains(InfoItem.of("Free", "2048"));
        }

    }

    @Test
    void componentsWithAProblemComeFirst() {
        contributors.put("ping", indicator(Health.up().build()));
        contributors.put("alpha", indicator(Health.up().build()));
        contributors.put("mail", indicator(Health.unknown().build()));
        contributors.put("redis", indicator(Health.outOfService().build()));
        contributors.put("db", indicator(Health.down().build()));

        assertThat(this.page.getRows().get()).extracting(TableRow::getId).containsExactly("db", "redis", "mail", "alpha", "ping");
        assertThat(this.components.count()).isEqualTo(5);
    }

    @Test
    void countingTheComponentsAsksNoneOfThem() {
        contributors.put("shopApi", (HealthIndicator) () -> {
            throw new IllegalStateException("asked");
        });

        assertThat(this.components.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @CsvSource({ "diskSpace, Disk space", "validationQuery, Validation query", "db, Db", "sslBundleURL, Ssl bundle URL", "Already Words, Already Words",
            "snake_case, snake_case", "x, X" })
    void nameWrittenAsOneWordIsShownAsWords(String name, String words) {
        assertThat(HealthComponents.words(name)).isEqualTo(words);
    }

    @ParameterizedTest
    @CsvSource({ "0, 0 B", "1023, 1023 B", "1024, 1.0 KB", "1572864, 1.5 MB", "494384795648, 460.4 GB" })
    void sizeIsShownInTheUnitThatReadsBest(long bytes, String size) {
        assertThat(HealthComponents.size(bytes)).isEqualTo(size);
    }

    @Test
    void whenContributorsAreNullThenThrow() {
        assertThatIllegalArgumentException().isThrownBy(() -> new HealthComponents(null)).withMessage("contributors cannot be null");
    }

    private TableRow row(String id) {
        return this.page.getRows().get().stream().filter(row -> row.getId().equals(id)).findFirst().orElseThrow();
    }

    static HealthIndicator indicator(Health health) {
        return () -> health;
    }

    /**
     * Contributors backed by a map, which reflect its changes as a registry does.
     */
    static HealthContributors contributors(Map<String, HealthContributor> contributors) {
        return new HealthContributors() {

            @Override
            public HealthContributor getContributor(String name) {
                return contributors.get(name);
            }

            @Override
            public Stream<Entry> stream() {
                return contributors.entrySet().stream().map(entry -> new Entry(entry.getKey(), entry.getValue()));
            }

        };
    }

}
