package io.arconia.dev.ui.server.web;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.json.BasicJsonTester;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.arconia.dev.ui.api.ActionItem;
import io.arconia.dev.ui.api.BadgeEmphasis;
import io.arconia.dev.ui.api.Card;
import io.arconia.dev.ui.api.CardWidth;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.CardsPage;
import io.arconia.dev.ui.api.DevUiSection;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.LinkItem;
import io.arconia.dev.ui.api.LogItem;
import io.arconia.dev.ui.api.MappingItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.api.Tag;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiApi}.
 */
class DevUiApiTests {

    private final BasicJsonTester json = new BasicJsonTester(getClass());

    private static final DevUiIcons ICONS = new DevUiIcons(DevUiImportMap.load());

    private final DevUiLogs logs = new DevUiLogs();

    private final DevUiApi api = new DevUiApi(new DevUiPages(List.of(
            CardsPage.builder()
                    .id("dev-services")
                    .title("Dev Services")
                    .icon("container")
                    .cardWidth(CardWidth.WIDE)
                    .cards(() -> List.of(
                            Card.builder()
                                    .id("postgresql")
                                    .title("PostgreSQL")
                                    .description("Relational database")
                                    .status(Status.success("Running"))
                                    .items(List.of(
                                            InfoItem.of("Image", "postgres"),
                                            InfoItem.of("Ports", List.of("5432 → 54321", "9187 → 59187")),
                                            LinkItem.of("Console", "http://localhost:8080")))
                                    .build(),
                            Card.builder()
                                    .id("redis")
                                    .title("Redis & more")
                                    .items(List.of(LogItem.of("Logs", lines -> lines.accept("ready to accept connections"))))
                                    .build()))
                    .build(),
            CardsPage.builder()
                    .id("failing")
                    .title("Failing")
                    .order(10)
                    .cards(() -> {
                        throw new IllegalStateException("container runtime not available");
                    })
                    .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);

    @Test
    void pagesAreListedWithoutTheirContent() throws Exception {
        MockHttpServletResponse response = write("/api/pages");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).isEqualTo("application/json");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "navigation": [
                    { "page": { "id": "overview", "title": "Overview", "type": "overview", "icon": "house" } },
                    { "page": { "id": "dev-services", "title": "Dev Services", "type": "cards", "icon": "container" } },
                    { "page": { "id": "failing", "title": "Failing", "type": "cards", "icon": "layout-grid" } }
                  ]
                }
                """);
    }

    /**
     * The pages of a section come together under the section, wherever the section is listed.
     */
    @Test
    void pagesOfASectionAreListedUnderIt() throws Exception {
        DevUiApi sections = new DevUiApi(new DevUiPages(List.of(
                CardsPage.builder().id("environment").title("Environment").section(DevUiSection.CONFIGURATION).cards(List::of).build(),
                CardsPage.builder().id("services").title("Services").cards(List::of).build(),
                CardsPage.builder().id("properties").title("Properties").section(DevUiSection.CONFIGURATION).cards(List::of).build()),
                new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        sections.write("/api/pages", new MockHttpServletRequest("GET", "/api/pages"), response);

        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "navigation": [
                    { "page": { "id": "overview", "title": "Overview", "type": "overview", "icon": "house" } },
                    { "page": { "id": "services", "title": "Services", "type": "cards", "icon": "layout-grid" } },
                    {
                      "section": { "id": "configuration", "title": "Configuration", "icon": "sliders-horizontal" },
                      "pages": [
                        { "id": "environment", "title": "Environment", "type": "cards", "icon": "layout-grid" },
                        { "id": "properties", "title": "Properties", "type": "cards", "icon": "layout-grid" }
                      ]
                    }
                  ]
                }
                """);
    }

    @Test
    void pageIsReturnedWithItsContent() throws Exception {
        MockHttpServletResponse response = write("/api/pages/dev-services");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "id": "dev-services",
                  "title": "Dev Services",
                  "type": "cards",
                  "icon": "container",
                  "cardWidth": "wide",
                  "cards": [
                    {
                      "id": "postgresql",
                      "title": "PostgreSQL",
                      "description": "Relational database",
                      "status": { "text": "Running", "level": "success" },
                      "items": [
                        { "type": "info", "label": "Image", "values": [ "postgres" ] },
                        { "type": "info", "label": "Ports", "values": [ "5432 → 54321", "9187 → 59187" ] },
                        { "type": "link", "label": "Console", "url": "http://localhost:8080" }
                      ]
                    },
                    { "id": "redis", "title": "Redis & more", "items": [ { "type": "log", "label": "Logs" } ] }
                  ]
                }
                """);
    }

    @Test
    void whenThePageDoesNotExistThenNotFound() throws Exception {
        MockHttpServletResponse response = write("/api/pages/unknown");

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                { "error": { "status": 404, "message": "The page 'unknown' doesn't exist" } }
                """);
    }

    @Test
    void whenTheContentOfThePageCannotBeLoadedThenTheFailureIsReported() throws Exception {
        MockHttpServletResponse response = write("/api/pages/failing");

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getErrorMessage()).isNull();
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "error": {
                    "status": 500,
                    "message": "Couldn't load the page 'Failing': container runtime not available"
                  }
                }
                """);
    }

    @Test
    void itemHasItsIconWhenThereIsOneByThatNameAndTellsWhenItsValuesAreCode() throws Exception {
        DevUiApi icons = new DevUiApi(new DevUiPages(List.of(CardsPage.builder()
                .id("databases")
                .title("Databases")
                .cards(() -> List.of(Card.builder().id("postgresql").title("PostgreSQL").icon("database")
                        .documentation("https://example.org/docs/postgresql/").propertiesPrefix("spring.datasource").items(List.of(
                        InfoItem.builder().label("Image").value("postgres").icon("package").code(true).build(),
                        InfoItem.builder().label("Owner").value("shop").icon("no-such-icon").build(),
                        InfoItem.of("Size", "12 MB"))).build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        icons.write("/api/pages/databases", new MockHttpServletRequest("GET", "/api/pages/databases"), response);

        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "id": "databases",
                  "title": "Databases",
                  "type": "cards",
                  "icon": "layout-grid",
                  "cards": [
                    {
                      "id": "postgresql",
                      "title": "PostgreSQL",
                      "icon": "database",
                      "documentation": "https://example.org/docs/postgresql/",
                      "propertiesPrefix": "spring.datasource",
                      "items": [
                        { "type": "info", "label": "Image", "values": [ "postgres" ], "icon": "package", "code": true },
                        { "type": "info", "label": "Owner", "values": [ "shop" ] },
                        { "type": "info", "label": "Size", "values": [ "12 MB" ] }
                      ]
                    }
                  ]
                }
                """);
    }

    @Test
    void linkToPathOfTheApplicationStartsFromItsContextPath() throws Exception {
        DevUiApi links = new DevUiApi(new DevUiPages(List.of(CardsPage.builder()
                .id("docs")
                .title("Docs")
                .cards(() -> List.of(Card.builder().id("OpenAPI 3").title("OpenAPI")
                        .items(LinkItem.of("Swagger UI", "/swagger-ui.html"), LinkItem.of("Specification", "https://spec.openapis.org")).build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/shop/a/dev/api/pages/docs");
        request.setContextPath("/shop");
        MockHttpServletResponse response = new MockHttpServletResponse();

        links.write("/api/pages/docs", request, response);

        assertThat(this.json.from(response.getContentAsString())).extractingJsonPathArrayValue("$.cards[0].items[*].url")
                .containsExactly("/shop/swagger-ui.html", "https://spec.openapis.org");
        assertThat(this.json.from(response.getContentAsString())).extractingJsonPathStringValue("$.cards[0].id").isEqualTo("OpenAPI 3");
    }

    @Test
    void longTextOfCellIsShownInFullWithTheDetailsOfItsRow() throws Exception {
        String longText = "jdbc:postgresql://localhost:5432/catalog?ssl=true&sslmode=verify-full&applicationName=shop";
        DevUiApi tables = new DevUiApi(new DevUiPages(List.of(TablePage.builder()
                .id("tables")
                .title("Tables")
                .columns("Property", "Value", "Password")
                .rows(() -> List.of(
                        TableRow.builder().id("url").cells(List.of(TableCell.text("url"), TableCell.text(longText),
                                TableCell.secret(longText))).details(List.of(InfoItem.of("Source", "application.yaml"))).build(),
                        TableRow.builder().id("port").cells("port", "5432", "").build(),
                        // The first column is always shown in full, so its text is not repeated.
                        TableRow.builder().id("logger")
                                .cells("io.arconia.opentelemetry.autoconfigure.config.ReplacedSpringBootPropertiesApplicationListener", "INFO", "").build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        tables.write("/api/pages/tables", new MockHttpServletRequest("GET", "/api/pages/tables"), response);

        assertThat(this.json.from(response.getContentAsString())).extractingJsonPathValue("$.table.rows[0].details")
                .isEqualTo(List.of(Map.of("label", "Value", "values", List.of(longText)),
                        Map.of("label", "Source", "values", List.of("application.yaml"))));
        assertThat(this.json.from(response.getContentAsString())).doesNotHaveJsonPath("$.table.rows[1].details");
        assertThat(this.json.from(response.getContentAsString())).doesNotHaveJsonPath("$.table.rows[2].details");
    }

    @Test
    void longTextOfCellIsNotRepeatedWhenADetailOfItsRowTellsIt() throws Exception {
        String longText = "ResourceHttpRequestHandler [classpath [META-INF/resources/], classpath [resources/], classpath [static/]]";
        DevUiApi tables = new DevUiApi(new DevUiPages(List.of(TablePage.builder()
                .id("mappings")
                .title("Mappings")
                .columns("Path", "Handler")
                .rows(() -> List.of(TableRow.builder().id("resources").cells("/**", longText)
                        .details(List.of(InfoItem.builder().label("Handler").value(longText).code(true).build())).build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        tables.write("/api/pages/mappings", new MockHttpServletRequest("GET", "/api/pages/mappings"), response);

        assertThat(this.json.from(response.getContentAsString())).extractingJsonPathValue("$.table.rows[0].details")
                .isEqualTo(List.of(Map.of("label", "Handler", "values", List.of(longText), "code", true)));
    }

    @Test
    void pieceOfInformationWithoutValueIsShownWithDash() throws Exception {
        DevUiApi unknown = new DevUiApi(new DevUiPages(List.of(CardsPage.builder()
                .id("databases")
                .title("Databases")
                .cards(() -> List.of(Card.builder().id("postgresql").title("PostgreSQL")
                        .items(InfoItem.builder().label("Image").value(null).code(true).build())
                        .build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        unknown.write("/api/pages/databases", new MockHttpServletRequest("GET", "/api/pages/databases"), response);

        assertThat(this.json.from(response.getContentAsString())).extractingJsonPathValue("$.cards[0].items[0]")
                .isEqualTo(Map.of("type", "info", "label", "Image", "values", List.of("—")));
    }

    @Test
    @SuppressWarnings("NullAway")
    void whenTheSupplierOfThePageReturnsNullThenTheFailureSaysSo() throws Exception {
        DevUiApi nothing = new DevUiApi(new DevUiPages(List.of(CardsPage.builder().id("nothing").title("Nothing").cards(() -> null).build()),
                new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        nothing.write("/api/pages/nothing", new MockHttpServletRequest("GET", "/api/pages/nothing"), response);

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString())
                .contains("Couldn't load the page 'Nothing': The supplier of the cards of the page returned null");
    }

    @Test
    void whenThePageOfTheLogDoesNotExistThenTheStreamTellsWhy() throws Exception {
        MockHttpServletResponse response = write("/api/pages/unknown/logs");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).isEqualTo("event: failure\ndata: The page 'unknown' doesn't exist\n\n");
    }

    @Test
    void pageWithTheIdentifierLogsIsReturnedAndItsLogIsFound() throws Exception {
        this.logs.start();
        DevUiApi api = new DevUiApi(new DevUiPages(List.of(CardsPage.builder().id("logs").title("Logs")
                .cards(() -> List.of(Card.builder()
                        .id("main")
                        .title("Main")
                        .items(List.of(LogItem.of("Logs", lines -> lines.accept("started"))))
                        .build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse page = new MockHttpServletResponse();
        MockHttpServletRequest logRequest = new MockHttpServletRequest("GET", "/api/pages/logs/logs");
        logRequest.setParameter("card", "main");
        logRequest.setParameter("item", "Logs");
        MockHttpServletResponse log = new MockHttpServletResponse();

        api.write("/api/pages/logs", new MockHttpServletRequest("GET", "/api/pages/logs"), page);
        api.write("/api/pages/logs/logs", logRequest, log);

        assertThat(page.getStatus()).isEqualTo(200);
        assertThat(page.getContentType()).isEqualTo("application/json");
        assertThat(page.getContentAsString()).contains("\"id\":\"logs\"");
        assertThat(log.getContentAsString()).contains("data: started\n\n");
    }

    @Test
    void whenThereIsNoPageWithTheIdentifierLogsThenNotFound() throws Exception {
        MockHttpServletResponse response = write("/api/pages/logs");

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                { "error": { "status": 404, "message": "The page 'logs' doesn't exist" } }
                """);
    }

    /**
     * Which paths ask for something is up to {@link DevUiAddress}.
     */
    @Test
    void anythingElseIsNotFound() throws Exception {
        MockHttpServletResponse response = write("/api/unknown");

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(response.getContentType()).isEqualTo("application/json");
    }

    @Test
    void tablePageIsReturnedWithItsRows() throws Exception {
        DevUiApi tables = new DevUiApi(new DevUiPages(List.of(TablePage.builder()
                .id("environment")
                .title("Environment")
                .columns(List.of("Property", "Value"))
                .filterColumn("Value")
                .rows(() -> List.of(
                        TableRow.builder().id("server.port").cells("server.port", "8080")
                                .description("Server HTTP port.")
                                // The icon of a detail is not sent, because a column of labels
                                // doesn't need it.
                                .details(List.of(InfoItem.builder().label("Origin").value("application.yml - 3:9").icon("map-pin").build())).build(),
                        TableRow.builder().id("db.password")
                                .cells(List.of(TableCell.text("db.password"), TableCell.secret("s3cret"))).build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        tables.write("/api/pages/environment", new MockHttpServletRequest("GET", "/api/pages/environment"), response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "id": "environment",
                  "title": "Environment",
                  "type": "table",
                  "icon": "table",
                  "table": {
                    "columns": [ "Property", "Value" ],
                    "filterColumn": 1,
                    "rows": [
                      {
                        "id": "server.port",
                        "cells": [ { "type": "text", "text": "server.port" }, { "type": "text", "text": "8080" } ],
                        "description": "Server HTTP port.",
                        "details": [ { "label": "Origin", "values": [ "application.yml - 3:9" ] } ]
                      },
                      {
                        "id": "db.password",
                        "cells": [ { "type": "text", "text": "db.password" }, { "type": "secret", "text": "s3cret" } ]
                      }
                    ]
                  }
                }
                """);
    }

    @Test
    void tablePageIsReturnedWithTheOptionsOfItsChoicesOnce() throws Exception {
        List<String> levels = List.of("INFO", "DEBUG");
        DevUiApi tables = new DevUiApi(new DevUiPages(List.of(TablePage.builder()
                .id("loggers")
                .title("Loggers")
                .columns("Logger", "Level")
                .rows(() -> List.of(
                        TableRow.builder().id("ROOT").cells(List.of(TableCell.text("ROOT"), TableCell.choice("level", "INFO", levels))).build(),
                        TableRow.builder().id("shop")
                                .cells(List.of(TableCell.text("shop"), TableCell.choice("level", "Inherited", List.of("Inherited", "INFO", "DEBUG"))))
                                .build(),
                        TableRow.builder().id("web").cells(List.of(TableCell.text("web"), TableCell.choice("level", "DEBUG", List.of("INFO", "DEBUG")))).build()))
                .action("level", (rowId, value) -> {})
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        tables.write("/api/pages/loggers", new MockHttpServletRequest("GET", "/api/pages/loggers"), response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "id": "loggers",
                  "title": "Loggers",
                  "type": "table",
                  "icon": "table",
                  "table": {
                    "columns": [ "Logger", "Level" ],
                    "options": [ [ "INFO", "DEBUG" ], [ "Inherited", "INFO", "DEBUG" ] ],
                    "rows": [
                      {
                        "id": "ROOT",
                        "cells": [ { "type": "text", "text": "ROOT" }, { "type": "choice", "text": "INFO", "action": "level", "options": 0 } ]
                      },
                      {
                        "id": "shop",
                        "cells": [ { "type": "text", "text": "shop" }, { "type": "choice", "text": "Inherited", "action": "level", "options": 1 } ]
                      },
                      {
                        "id": "web",
                        "cells": [ { "type": "text", "text": "web" }, { "type": "choice", "text": "DEBUG", "action": "level", "options": 0 } ]
                      }
                    ]
                  }
                }
                """);
    }

    @Test
    void tablePageIsReturnedWithItsButtons() throws Exception {
        DevUiApi tables = new DevUiApi(new DevUiPages(List.of(TablePage.builder()
                .id("caches")
                .title("Caches")
                .columns("Cache", "Action")
                .rows(() -> List.of(TableRow.builder().id("products")
                        .cells(List.of(TableCell.text("products"), TableCell.button("clear", "Clear"))).build()))
                .action("clear", (rowId, value) -> {})
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        tables.write("/api/pages/caches", new MockHttpServletRequest("GET", "/api/pages/caches"), response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "id": "caches",
                  "title": "Caches",
                  "type": "table",
                  "icon": "table",
                  "table": {
                    "columns": [ "Cache", "Action" ],
                    "rows": [
                      {
                        "id": "products",
                        "cells": [ { "type": "text", "text": "products" }, { "type": "button", "text": "Clear", "action": "clear" } ]
                      }
                    ]
                  }
                }
                """);
    }

    @Test
    void tablePageIsReturnedWithItsStatuses() throws Exception {
        DevUiApi tables = new DevUiApi(new DevUiPages(List.of(TablePage.builder()
                .id("components")
                .title("Components")
                .columns("Component", "Status")
                .rows(() -> List.of(
                        TableRow.builder().id("db")
                                .cells(List.of(TableCell.text("db"), TableCell.status(Status.success("Up")))).build(),
                        TableRow.builder().id("mail")
                                .cells(List.of(TableCell.text("mail"), TableCell.status(Status.neutral("Unknown")))).build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        tables.write("/api/pages/components", new MockHttpServletRequest("GET", "/api/pages/components"), response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "id": "components",
                  "title": "Components",
                  "type": "table",
                  "icon": "table",
                  "table": {
                    "columns": [ "Component", "Status" ],
                    "rows": [
                      { "id": "db", "cells": [ { "type": "text", "text": "db" }, { "type": "status", "text": "Up", "level": "success" } ] },
                      { "id": "mail", "cells": [ { "type": "text", "text": "mail" }, { "type": "status", "text": "Unknown", "level": "neutral" } ] }
                    ]
                  }
                }
                """);
    }

    @Test
    void tablePageIsReturnedWithItsBadgesAndLinks() throws Exception {
        DevUiApi tables = new DevUiApi(new DevUiPages(List.of(TablePage.builder()
                .id("endpoints")
                .title("Endpoints")
                .columns("Path", "Method")
                .copyColumn("Path")
                .rows(() -> List.of(
                        TableRow.builder().id("command")
                                .cells(List.of(TableCell.code("curl /products"), TableCell.text(""))).build(),
                        TableRow.builder().id("products")
                                .cells(List.of(TableCell.link("/products", "/products"), TableCell.badge("GET", BadgeEmphasis.LOW))).build(),
                        TableRow.builder().id("guide")
                                .cells(List.of(TableCell.link("Guide", "https://example.com/guide"), TableCell.badge("Any"))).build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/shop/a/dev/api/pages/endpoints");
        request.setContextPath("/shop");
        MockHttpServletResponse response = new MockHttpServletResponse();

        tables.write("/api/pages/endpoints", request, response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "id": "endpoints",
                  "title": "Endpoints",
                  "type": "table",
                  "icon": "table",
                  "table": {
                    "columns": [ "Path", "Method" ],
                    "copyColumn": 0,
                    "rows": [
                      {
                        "id": "command",
                        "cells": [ { "type": "text", "text": "curl /products", "code": true }, { "type": "text", "text": "" } ]
                      },
                      {
                        "id": "products",
                        "cells": [
                          { "type": "link", "text": "/products", "url": "/shop/products" },
                          { "type": "badge", "text": "GET", "emphasis": "low" }
                        ]
                      },
                      {
                        "id": "guide",
                        "cells": [
                          { "type": "link", "text": "Guide", "url": "https://example.com/guide" },
                          { "type": "badge", "text": "Any" }
                        ]
                      }
                    ]
                  }
                }
                """);
    }

    @Test
    void tablePageWithAButtonForAnActionItDoesNotDeclareFails() throws Exception {
        DevUiApi tables = new DevUiApi(new DevUiPages(List.of(TablePage.builder()
                .id("caches")
                .title("Caches")
                .columns("Cache", "Action")
                .rows(() -> List.of(TableRow.builder().id("products")
                        .cells(List.of(TableCell.text("products"), TableCell.button("clear", "Clear"))).build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        tables.write("/api/pages/caches", new MockHttpServletRequest("GET", "/api/pages/caches"), response);

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString())
                .contains("The row 'products' offers a button for the action 'clear', which the page doesn't declare");
    }

    @Test
    void linkIsReturnedWithItsIconWhenItHasOneOfItsOwn() throws Exception {
        DevUiApi cards = new DevUiApi(new DevUiPages(List.of(CardsPage.builder()
                .id("services")
                .title("Services")
                .cards(() -> List.of(Card.builder().id("lgtm").title("Grafana LGTM")
                        .items(LinkItem.of("Grafana", "http://localhost:3000", "chart-spline"), LinkItem.of("Prometheus", "/prometheus"))
                        .build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        cards.write("/api/pages/services", new MockHttpServletRequest("GET", "/api/pages/services"), response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "id": "services",
                  "title": "Services",
                  "type": "cards",
                  "icon": "layout-grid",
                  "cards": [
                    {
                      "id": "lgtm",
                      "title": "Grafana LGTM",
                      "items": [
                        { "type": "link", "label": "Grafana", "url": "http://localhost:3000", "icon": "chart-spline" },
                        { "type": "link", "label": "Prometheus", "url": "/prometheus" }
                      ]
                    }
                  ]
                }
                """);
    }

    @Test
    void cardIsReturnedWithItsMappings() throws Exception {
        DevUiApi cards = new DevUiApi(new DevUiPages(List.of(CardsPage.builder()
                .id("services")
                .title("Services")
                .cards(() -> List.of(Card.builder().id("redis").title("Redis")
                        .items(MappingItem.builder().label("Ports").mapping("6379", "56379").mapping("8001", "8001").icon("network")
                                .description("The ports of the container.").collapseAfter(6).build(),
                                MappingItem.builder().label("Volumes").mapping("/data", "/tmp/redis").build())
                        .build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        cards.write("/api/pages/services", new MockHttpServletRequest("GET", "/api/pages/services"), response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "id": "services",
                  "title": "Services",
                  "type": "cards",
                  "icon": "layout-grid",
                  "cards": [
                    {
                      "id": "redis",
                      "title": "Redis",
                      "items": [
                        {
                          "type": "mapping",
                          "label": "Ports",
                          "icon": "network",
                          "description": "The ports of the container.",
                          "mappings": [
                            { "from": "6379", "to": "56379" },
                            { "from": "8001", "to": "8001" }
                          ],
                          "collapseAfter": 6
                        },
                        {
                          "type": "mapping",
                          "label": "Volumes",
                          "mappings": [
                            { "from": "/data", "to": "/tmp/redis" }
                          ]
                        }
                      ]
                    }
                  ]
                }
                """);
    }

    @Test
    void cardIsReturnedWithItsTags() throws Exception {
        DevUiApi cards = new DevUiApi(new DevUiPages(List.of(CardsPage.builder()
                .id("services")
                .title("Services")
                .cards(() -> List.of(Card.builder().id("redis").title("Redis")
                        .tags(new Tag("Shared", "Other applications can connect to it."), Tag.of("Discovered")).build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        cards.write("/api/pages/services", new MockHttpServletRequest("GET", "/api/pages/services"), response);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                {
                  "id": "services",
                  "title": "Services",
                  "type": "cards",
                  "icon": "layout-grid",
                  "cards": [
                    {
                      "id": "redis",
                      "title": "Redis",
                      "tags": [
                        { "text": "Shared", "description": "Other applications can connect to it." },
                        { "text": "Discovered" }
                      ],
                      "items": []
                    }
                  ]
                }
                """);
    }

    @Test
    void cardsPageWithAnActionItemFails() throws Exception {
        DevUiApi cards = new DevUiApi(new DevUiPages(List.of(CardsPage.builder()
                .id("caching")
                .title("Caching")
                .cards(() -> List.of(Card.builder().id("caches").title("Caches").items(ActionItem.of("Clear all caches", "clear-all")).build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        cards.write("/api/pages/caching", new MockHttpServletRequest("GET", "/api/pages/caching"), response);

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString())
                .contains("The item 'Clear all caches' offers the action 'clear-all', which only the card of a module can declare");
    }

    @Test
    void tablePageWithAChoiceForAnActionItDoesNotDeclareFails() throws Exception {
        DevUiApi tables = new DevUiApi(new DevUiPages(List.of(TablePage.builder()
                .id("loggers")
                .title("Loggers")
                .columns("Logger", "Level")
                .rows(() -> List.of(TableRow.builder().id("ROOT")
                        .cells(List.of(TableCell.text("ROOT"), TableCell.choice("level", "INFO", List.of("INFO")))).build()))
                .build()), new DevUiIcons(DevUiImportMap.load())), this.logs, application(), noModules(), ICONS);
        MockHttpServletResponse response = new MockHttpServletResponse();

        tables.write("/api/pages/loggers", new MockHttpServletRequest("GET", "/api/pages/loggers"), response);

        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString()).contains("Couldn't load the page 'Loggers': "
                + "The row 'ROOT' offers a choice for the action 'level', which the page doesn't declare");
    }

    /**
     * What the overview shows is up to {@link DevUiApplication}.
     */
    @Test
    void overviewOfTheApplicationIsThePageTheDevUiProvidesItself() throws Exception {
        MockHttpServletResponse response = write("/api/pages/overview");

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(this.json.from(response.getContentAsString()))
                .extractingJsonPathStringValue("$.type").isEqualTo("overview");
        assertThat(this.json.from(response.getContentAsString()))
                .extractingJsonPathStringValue("$.application.name").isEqualTo("catalog-service");
    }

    private static DevUiModules noModules() {
        return new DevUiModules(List.of(), new DevUiIcons(DevUiImportMap.load()));
    }

    private static DevUiApplication application() {
        GenericApplicationContext applicationContext = new GenericApplicationContext();
        TestPropertyValues.of("spring.application.name=catalog-service", "spring.application.version=1.4.0").applyTo(applicationContext);
        applicationContext.refresh();
        return new DevUiApplication(applicationContext);
    }

    private MockHttpServletResponse write(String path) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        this.api.write(path, new MockHttpServletRequest("GET", path), response);
        return response;
    }

}
