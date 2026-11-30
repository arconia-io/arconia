package io.arconia.dev.ui.server.web;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.test.json.BasicJsonTester;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.arconia.dev.ui.api.ActionItem;
import io.arconia.dev.ui.api.Card;
import io.arconia.dev.ui.api.CardsPage;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.LinkItem;
import io.arconia.dev.ui.api.LogItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiModulesApi}, through {@link DevUiApi}.
 */
@ExtendWith(OutputCaptureExtension.class)
class DevUiModulesApiTests {

    private final BasicJsonTester json = new BasicJsonTester(getClass());

    private final DevUiIcons icons = new DevUiIcons(DevUiImportMap.load());

    private final DevUiLogs logs = new DevUiLogs();

    private final DevUiModule cache = DevUiModule.builder()
                    .id("cache")
                    .title("Cache")
                    .description("The caches of this application.")
                    .icon("database-zap")
                    .documentation("https://docs.spring.io/spring-boot/reference/io/caching.html")
                    .propertiesPrefix("spring.cache")
                    .library("Spring Boot", SpringApplication.class)
                    .library("Tests", DevUiModulesApiTests.class)
                    .status(() -> Status.success("2 caches"))
                    .items(() -> List.of(
                            InfoItem.of("Cache managers", "cacheManager"),
                            LinkItem.of("Console", "/cache-console"),
                            ActionItem.builder().label("Clear all caches").action("clear-all").icon("eraser")
                                    .message("All caches were cleared").confirmation("Clear the caches?", "This empties every cache.").build()))
                    .action("clear-all", () -> {})
                    .page(TablePage.builder()
                            .id("caches")
                            .title("Caches")
                            .icon("database")
                            .columns("Cache", "Entries")
                            .rows(() -> List.of(TableRow.builder().id("products").cells("products", "128").build()))
                            .build(), () -> 2)
                    .page(CardsPage.builder()
                            .id("managers")
                            .title("Managers")
                            .cards(() -> List.of(Card.builder().id("cacheManager").title("cacheManager")
                                    .items(LogItem.of("Evictions", lines -> lines.accept("evicted products::42"))).build()))
                            .build())
                    .build();

    private final DevUiModule flyway = DevUiModule.builder()
                    .id("flyway")
                    .title("Flyway")
                    .order(10)
                    .items(() -> {
                        throw new IllegalStateException("no data source");
                    })
                    .page(TablePage.builder().id("migrations").title("Migrations").columns("Version").rows(() -> {
                        throw new IllegalStateException("no data source");
                    }).build(), () -> 7)
                    .build();

    private final DevUiApi api = api(this.cache, this.flyway);

    @Nested
    class Modules {

        @Test
        void modulesAreListedInTheNavigationAfterTheOverview() throws Exception {
            MockHttpServletResponse response = write(api, "/api/pages");

            assertThat(json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                    {
                      "navigation": [
                        { "page": { "id": "overview", "title": "Overview", "type": "overview", "icon": "house" } },
                        { "page": { "id": "modules", "title": "Modules", "type": "modules", "icon": "blocks" } }
                      ]
                    }
                    """);
        }

        @Test
        void applicationWithoutModulesHasNoPageForThem() throws Exception {
            DevUiApi withoutModules = api();

            assertThat(json.from(write(withoutModules, "/api/pages").getContentAsString()))
                    .extractingJsonPathArrayValue("$.navigation[*].page.id").containsExactly("overview");
            MockHttpServletResponse response = write(withoutModules, "/api/pages/modules");
            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString()).contains("The page 'modules' doesn't exist");
        }

        @Test
        void cardOfAModuleShowsWhatItSupplies() throws Exception {
            MockHttpServletResponse response = write(api(cache), "/api/pages/modules");

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentType()).isEqualTo("application/json");
            assertThat(json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                    {
                      "id": "modules",
                      "title": "Modules",
                      "type": "modules",
                      "icon": "blocks",
                      "modules": [
                        {
                          "id": "cache",
                          "title": "Cache",
                          "description": "The caches of this application.",
                          "icon": "database-zap",
                          "documentation": "https://docs.spring.io/spring-boot/reference/io/caching.html",
                          "propertiesPrefix": "spring.cache",
                          "libraries": [ { "name": "Spring Boot", "version": "%s" }, { "name": "Tests" } ],
                          "pages": [
                            { "id": "caches", "title": "Caches", "icon": "database", "count": 2 },
                            { "id": "managers", "title": "Managers", "icon": "layout-grid" }
                          ],
                          "status": { "text": "2 caches", "level": "success" },
                          "items": [
                            { "type": "info", "label": "Cache managers", "values": [ "cacheManager" ] },
                            { "type": "link", "label": "Console", "url": "/app/cache-console" },
                            { "type": "action", "label": "Clear all caches", "icon": "eraser", "action": "clear-all",
                              "message": "All caches were cleared", "confirmation": "This empties every cache.", "confirmationTitle": "Clear the caches?" }
                          ]
                        }
                      ]
                    }
                    """.formatted(SpringBootVersion.getVersion()));
        }

        @Test
        void moduleThatFailsSaysSoOnItsCard(CapturedOutput output) throws Exception {
            MockHttpServletResponse response = write(api(flyway), "/api/pages/modules");

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                    {
                      "id": "modules",
                      "title": "Modules",
                      "type": "modules",
                      "icon": "blocks",
                      "modules": [
                        {
                          "id": "flyway",
                          "title": "Flyway",
                          "icon": "package",
                          "libraries": [],
                          "pages": [ { "id": "migrations", "title": "Migrations", "icon": "table" } ],
                          "error": "Couldn't load the module 'Flyway': no data source"
                        }
                      ]
                    }
                    """);
            assertThat(output).contains("Cannot load the content of the Dev UI module 'flyway'")
                    .contains("java.lang.IllegalStateException: no data source");
        }

        @Test
        void moduleThatFailsLeavesTheOthersAlone() throws Exception {
            MockHttpServletResponse response = write(api, "/api/pages/modules");

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(json.from(response.getContentAsString())).extractingJsonPathArrayValue("$.modules[*].id").containsExactly("cache", "flyway");
            assertThat(json.from(response.getContentAsString())).extractingJsonPathArrayValue("$.modules[0].items[*].label")
                    .containsExactly("Cache managers", "Console", "Clear all caches");
            assertThat(json.from(response.getContentAsString())).extractingJsonPathValue("$.modules[0].error").isNull();
        }

        @Test
        void cardWithAnActionTheModuleDoesNotDeclareFails() throws Exception {
            DevUiApi undeclared = api(DevUiModule.builder().id("cache").title("Cache")
                    .items(() -> List.of(ActionItem.of("Clear all caches", "clear-all"))).build());

            assertThat(json.from(write(undeclared, "/api/pages/modules").getContentAsString()))
                    .extractingJsonPathStringValue("$.modules[0].error")
                    .isEqualTo("Couldn't load the module 'Cache': "
                            + "The item 'Clear all caches' offers the action 'clear-all', which the module doesn't declare");
        }

        @Test
        void cardWithALogFails() throws Exception {
            DevUiApi withLog = api(DevUiModule.builder().id("cache").title("Cache")
                    .items(() -> List.of(LogItem.of("Evictions", lines -> {}))).build());

            assertThat(json.from(write(withLog, "/api/pages/modules").getContentAsString()))
                    .extractingJsonPathStringValue("$.modules[0].error")
                    .endsWith("The item 'Evictions' is a log, which only a card of a page can have");
        }

        @Test
        void cardWhoseItemsAreNullFails() throws Exception {
            DevUiApi nothing = api(DevUiModule.builder().id("cache").title("Cache").items(() -> null).build());

            assertThat(json.from(write(nothing, "/api/pages/modules").getContentAsString()))
                    .extractingJsonPathStringValue("$.modules[0].error")
                    .endsWith("The supplier of the items of the module returned null");
        }

        @Test
        void itemWithAnUnknownIconIsShownWithoutIt() throws Exception {
            DevUiApi unknownIcon = api(DevUiModule.builder().id("cache").title("Cache")
                    .items(() -> List.of(InfoItem.builder().label("Provider").value("Caffeine").icon("no-such-icon").build())).build());

            MockHttpServletResponse response = write(unknownIcon, "/api/pages/modules");

            assertThat(json.from(response.getContentAsString())).extractingJsonPathValue("$.modules[0].items[0].icon").isNull();
        }

    }

    @Nested
    class Pages {

        @Test
        void pageOfAModuleComesWithItsModule() throws Exception {
            MockHttpServletResponse response = write(api, "/api/modules/cache/pages/caches");

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                    {
                      "module": {
                        "id": "cache",
                        "title": "Cache",
                        "description": "The caches of this application.",
                        "icon": "database-zap",
                        "documentation": "https://docs.spring.io/spring-boot/reference/io/caching.html",
                        "propertiesPrefix": "spring.cache",
                        "libraries": [ { "name": "Spring Boot", "version": "%s" }, { "name": "Tests" } ],
                        "pages": [
                          { "id": "caches", "title": "Caches", "icon": "database" },
                          { "id": "managers", "title": "Managers", "icon": "layout-grid" }
                        ]
                      },
                      "page": {
                        "id": "caches",
                        "title": "Caches",
                        "type": "table",
                        "icon": "database",
                        "table": {
                          "columns": [ "Cache", "Entries" ],
                          "rows": [
                            { "id": "products", "cells": [ { "type": "text", "text": "products" }, { "type": "text", "text": "128" } ] }
                          ]
                        }
                      }
                    }
                    """.formatted(SpringBootVersion.getVersion()));
        }

        @Test
        void pageOfAModuleThatFailsIsReported(CapturedOutput output) throws Exception {
            MockHttpServletResponse response = write(api, "/api/modules/flyway/pages/migrations");

            assertThat(response.getStatus()).isEqualTo(500);
            assertThat(response.getContentAsString()).contains("Couldn't load the page 'Migrations': no data source");
            assertThat(output).contains("Cannot load the content of the Dev UI page 'flyway/migrations'");
        }

        @Test
        void unknownModuleIsNotFound() throws Exception {
            MockHttpServletResponse response = write(api, "/api/modules/unknown/pages/caches");

            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString()).contains("The module 'unknown' doesn't exist");
        }

        @Test
        void unknownPageOfAModuleIsNotFound() throws Exception {
            MockHttpServletResponse response = write(api, "/api/modules/cache/pages/unknown");

            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString()).contains("The module 'Cache' has no page 'unknown'");
        }

        @ParameterizedTest
        @ValueSource(strings = { "modules", "overview" })
        void pageOfAModuleCanHaveTheIdentifierOfAPageOfTheDevUi(String id) throws Exception {
            DevUiApi modulith = api(DevUiModule.builder().id("modulith").title("Spring Modulith")
                    .page(TablePage.builder().id(id).title("Mine").columns("Module").rows(List::of).build())
                    .build());

            MockHttpServletResponse response = write(modulith, "/api/modules/modulith/pages/" + id);

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentAsString()).contains("\"title\":\"Mine\"");
        }

        @Test
        void logOfACardOfAPageOfAModuleIsFollowed() throws Exception {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/modules/cache/pages/managers/logs");
            request.setParameter("card", "cacheManager");
            request.setParameter("item", "Evictions");
            MockHttpServletResponse response = new MockHttpServletResponse();
            logs.start();

            api.write("/api/modules/cache/pages/managers/logs", request, response);

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentAsString()).contains("data: evicted products::42");
        }

        @Test
        void logOfAnUnknownPageOfAModuleTellsWhyAsAStream() throws Exception {
            MockHttpServletResponse response = write(api, "/api/modules/cache/pages/unknown/logs");

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentAsString()).isEqualTo("event: failure\ndata: The module 'Cache' has no page 'unknown'\n\n");
        }

    }

    @Nested
    class Loading {

        @Test
        void cardsAreLoadedAtTheSameTime() throws Exception {
            CountDownLatch second = new CountDownLatch(1);
            DevUiApi parallel = api(Duration.ofSeconds(10),
                    DevUiModule.builder().id("first").title("First")
                            .items(() -> List.of(InfoItem.of("Second loaded", String.valueOf(await(second)))))
                            .build(),
                    DevUiModule.builder().id("second").title("Second")
                            .items(() -> {
                                second.countDown();
                                return List.of();
                            })
                            .build());

            MockHttpServletResponse response = write(parallel, "/api/pages/modules");

            assertThat(json.from(response.getContentAsString())).extractingJsonPathArrayValue("$.modules[0].items[0].values")
                    .containsExactly("true");
        }

        @Test
        void cardThatTakesTooLongSaysSoAndIsLoadedAgainByTheNextLookAtThePage() throws Exception {
            CountDownLatch release = new CountDownLatch(1);
            AtomicInteger loads = new AtomicInteger();
            DevUiApi limited = api(Duration.ofMillis(200),
                    DevUiModule.builder().id("quick").title("Quick").items(() -> List.of(InfoItem.of("Ready", "Yes"))).build(),
                    DevUiModule.builder().id("slow").title("Slow")
                            .status(() -> Status.success("Connected"))
                            .items(() -> {
                                loads.incrementAndGet();
                                await(release);
                                return List.of(InfoItem.of("Server", "db.example.com"));
                            })
                            .page(TablePage.builder().id("tables").title("Tables").columns("Table").rows(List::of).build(), () -> 3)
                            .build());

            String first = write(limited, "/api/pages/modules").getContentAsString();

            assertThat(json.from(first)).isStrictlyEqualToJson("""
                    {
                      "id": "modules", "title": "Modules", "type": "modules", "icon": "blocks",
                      "modules": [
                        {
                          "id": "quick", "title": "Quick", "icon": "package", "libraries": [], "pages": [],
                          "items": [ { "type": "info", "label": "Ready", "values": [ "Yes" ] } ]
                        },
                        {
                          "id": "slow", "title": "Slow", "icon": "package", "libraries": [],
                          "pages": [ { "id": "tables", "title": "Tables", "icon": "table" } ],
                          "status": { "text": "Took too long", "level": "neutral" },
                          "items": []
                        }
                      ]
                    }
                    """);

            release.countDown();
            String later = write(limited, "/api/pages/modules").getContentAsString();

            assertThat(json.from(later)).extractingJsonPathStringValue("$.modules[1].status.text").isEqualTo("Connected");
            assertThat(json.from(later)).extractingJsonPathArrayValue("$.modules[1].pages[*].count").containsExactly(3);
            assertThat(loads).hasValue(2);
        }

        /**
         * Waiting for each card in turn would take the time limit five times over. The bound
         * leaves room for a slow machine and still fails when the page waits per card.
         */
        @Test
        void pageWaitsOnceForAllTheCards() throws Exception {
            CountDownLatch release = new CountDownLatch(1);
            DevUiModule[] slow = IntStream.range(0, 5)
                    .mapToObj(number -> DevUiModule.builder().id("slow-" + number).title("Slow " + number)
                            .items(() -> List.of(InfoItem.of("Released", String.valueOf(await(release)))))
                            .build())
                    .toArray(DevUiModule[]::new);
            Duration timeLimit = Duration.ofSeconds(1);
            DevUiApi limited = api(timeLimit, slow);

            long start = System.nanoTime();
            String modules = write(limited, "/api/pages/modules").getContentAsString();
            Duration waited = Duration.ofNanos(System.nanoTime() - start);
            release.countDown();

            assertThat(json.from(modules)).extractingJsonPathArrayValue("$.modules[*].status.text")
                    .containsOnly("Took too long").hasSize(5);
            assertThat(waited).isLessThan(timeLimit.multipliedBy(slow.length - 1));
        }

        private static boolean await(CountDownLatch latch) {
            try {
                return latch.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return false;
            }
        }

    }

    private DevUiApi api(Duration cardTimeLimit, DevUiModule... modules) {
        return new DevUiApi(new DevUiPages(List.of(), this.icons), this.logs, application(),
                new DevUiModules(List.of(modules), this.icons), this.icons, cardTimeLimit);
    }

    private DevUiApi api(DevUiModule... modules) {
        return new DevUiApi(new DevUiPages(List.of(), this.icons), this.logs, application(),
                new DevUiModules(List.of(modules), this.icons), this.icons);
    }

    private static MockHttpServletResponse write(DevUiApi api, String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setContextPath("/app");
        MockHttpServletResponse response = new MockHttpServletResponse();
        api.write(path, request, response);
        return response;
    }

    private static DevUiApplication application() {
        GenericApplicationContext applicationContext = new GenericApplicationContext();
        applicationContext.refresh();
        return new DevUiApplication(applicationContext);
    }

}
