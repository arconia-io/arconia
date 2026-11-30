package io.arconia.dev.ui.server.web;

import java.util.List;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.arconia.dev.ui.api.Card;
import io.arconia.dev.ui.api.CardsPage;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.LinkItem;
import io.arconia.dev.ui.api.LogItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.server.web.DevUiJson.CardItemJson;
import io.arconia.dev.ui.server.web.DevUiJson.PageJson;
import io.arconia.dev.ui.server.web.DevUiJson.TableRowJson;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * Unit tests for {@link DevUiPageContent}.
 */
@ExtendWith(OutputCaptureExtension.class)
class DevUiPageContentTests {

    private final DevUiLogs logs = new DevUiLogs();

    private final DevUiPageContent content = new DevUiPageContent(new DevUiIcons(DevUiImportMap.load()), this.logs);

    @Nested
    class Content {

        @Test
        void pageIsReturnedWithItsContentAndTheGivenIcon() {
            CardsPage page = CardsPage.builder()
                    .id("databases")
                    .title("Databases")
                    .cards(() -> List.of(Card.builder().id("postgresql").title("PostgreSQL").items(InfoItem.of("Image", "postgres")).build()))
                    .build();

            PageJson pageJson = content.of(page, "database", request());

            assertThat(pageJson.id()).isEqualTo("databases");
            assertThat(pageJson.icon()).isEqualTo("database");
            assertThat(pageJson.cards()).singleElement().satisfies(card -> {
                assertThat(card.id()).isEqualTo("postgresql");
                assertThat(card.items()).extracting(CardItemJson::label).containsExactly("Image");
            });
        }

        @Test
        void itemHasItsIconWhenThereIsOneByThatName(CapturedOutput output) {
            CardsPage page = CardsPage.builder()
                    .id("databases")
                    .title("Databases")
                    .cards(() -> List.of(Card.builder().id("postgresql").title("PostgreSQL").icon("database").items(List.of(
                            InfoItem.builder().label("Image").value("postgres").icon("package").build(),
                            InfoItem.builder().label("Owner").value("shop").icon("no-such-icon").build(),
                            InfoItem.of("Size", "12 MB"))).build()))
                    .build();

            PageJson pageJson = content.of(page, "layout-grid", request());
            content.of(page, "layout-grid", request());

            assertThat(pageJson.cards()).singleElement().satisfies(card -> {
                assertThat(card.icon()).isEqualTo("database");
                assertThat(card.items()).extracting(CardItemJson::icon).containsExactly("package", null, null);
            });
            assertThat(output.getOut().split(
                    "The Dev UI page 'Databases' has a card or an item with the icon 'no-such-icon', and there is no icon with that name", -1))
                    .hasSize(2);
        }

        @Test
        void itemOfAModuleHasItsIconWhenThereIsOneByThatName(CapturedOutput output) {
            DevUiModule module = DevUiModule.builder().id("cache").title("Cache").build();

            assertThat(content.itemIcon(module, "package")).isEqualTo("package");
            assertThat(content.itemIcon(module, null)).isNull();
            assertThat(content.itemIcon(module, "no-such-icon")).isNull();
            assertThat(content.itemIcon(module, "no-such-icon")).isNull();

            assertThat(output.getOut().split(
                    "The Dev UI module 'Cache' has an item with the icon 'no-such-icon', and there is no icon with that name", -1))
                    .hasSize(2);
        }

        @Test
        void whenSeveralCardsHaveTheSameIdentifierThenThePageFails() {
            CardsPage page = CardsPage.builder()
                    .id("databases")
                    .title("Databases")
                    .cards(() -> List.of(
                            Card.builder().id("postgresql").title("First").build(),
                            Card.builder().id("postgresql").title("Second").build()))
                    .build();

            assertThatIllegalStateException().isThrownBy(() -> content.of(page, "layout-grid", request()))
                    .withMessage("There are several cards with the identifier 'postgresql'");
        }

        @Test
        void whenSeveralRowsHaveTheSameIdentifierThenThePageFails() {
            TablePage page = TablePage.builder()
                    .id("tables")
                    .title("Tables")
                    .columns("Name", "Rows")
                    .rows(() -> List.of(
                            TableRow.builder().id("orders").cells("orders", "12").build(),
                            TableRow.builder().id("orders").cells("orders", "13").build()))
                    .build();

            assertThatIllegalStateException().isThrownBy(() -> content.of(page, "table", request()))
                    .withMessage("There are several rows with the identifier 'orders'");
        }

        @Test
        void whenRowsMissCellsThenTheyAreShownWithOneWarning(CapturedOutput output) {
            TablePage page = TablePage.builder()
                    .id("tables")
                    .title("Tables")
                    .columns("Name", "Rows")
                    .rows(() -> List.of(
                            TableRow.builder().id("orders").cells("orders", "12").build(),
                            TableRow.builder().id("invoices").cells("invoices").build(),
                            TableRow.builder().id("customers").cells("customers").build()))
                    .build();

            PageJson pageJson = content.of(page, "table", request());
            content.of(page, "table", request());

            assertThat(pageJson.table()).isNotNull();
            assertThat(pageJson.table().rows()).extracting(TableRowJson::id).containsExactly("orders", "invoices", "customers");
            assertThat(output.getOut().split(
                    "The Dev UI page 'Tables' has rows that don't have one cell for each of its 2 columns, such as the row 'invoices'", -1))
                    .hasSize(2);
        }

    }

    @Nested
    class Logs {

        private final CardsPage page = CardsPage.builder()
                .id("dev-services")
                .title("Dev Services")
                .cards(() -> List.of(
                        Card.builder().id("postgresql").title("PostgreSQL").items(LinkItem.of("Console", "http://localhost:8080")).build(),
                        Card.builder()
                                .id("redis")
                                .title("Redis & more")
                                .items(LogItem.of("Logs", lines -> lines.accept("ready to accept connections")),
                                        LinkItem.of("Console", "http://localhost:8001"))
                                .build()))
                .build();

        @Test
        void logIsFoundByTheIdentifierOfItsCardAndTheLabelOfItsItem() throws Exception {
            logs.start();
            MockHttpServletResponse response = new MockHttpServletResponse();

            content.writeLog(this.page, "redis", "Logs", response);

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentType()).isEqualTo("text/event-stream;charset=UTF-8");
            assertThat(response.getContentAsString()).startsWith("data: ready to accept connections\n\n");
        }

        @ParameterizedTest
        @CsvSource({ "postgresql, Logs", "redis, Console", "Redis & more, Logs", "unknown, Logs" })
        void whenThereIsNoSuchLogThenTheStreamTellsWhy(String card, String item) throws Exception {
            MockHttpServletResponse response = new MockHttpServletResponse();

            content.writeLog(this.page, card, item, response);

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentType()).isEqualTo("text/event-stream;charset=UTF-8");
            assertThat(response.getContentAsString())
                    .isEqualTo("event: failure\ndata: The page 'Dev Services' has no log '%s' for the card '%s'\n\n".formatted(item, card));
        }

        @Test
        void pageWithoutCardsHasNoLog() throws Exception {
            TablePage tables = TablePage.builder().id("tables").title("Tables").columns("Name").rows(List::of).build();
            MockHttpServletResponse response = new MockHttpServletResponse();

            content.writeLog(tables, "orders", "Logs", response);

            assertThat(response.getContentAsString())
                    .isEqualTo("event: failure\ndata: The page 'Tables' has no log 'Logs' for the card 'orders'\n\n");
        }

        @Test
        void whenTheCardsOfTheLogCannotBeSuppliedThenTheStreamTellsWhy(CapturedOutput output) throws Exception {
            CardsPage broken = CardsPage.builder().id("broken").title("Broken")
                    .cards(() -> {
                        throw new IllegalStateException("No connection");
                    })
                    .build();
            MockHttpServletResponse response = new MockHttpServletResponse();

            content.writeLog(broken, "main", "Logs", response);

            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(response.getContentAsString())
                    .isEqualTo("event: failure\ndata: Couldn't load the page 'Broken': No connection\n\n");
            assertThat(output).contains("Cannot load the content of the Dev UI page 'broken'");
        }

    }

    @Nested
    class Failures {

        @Test
        void failureIsLoggedAndToldWithItsMessage(CapturedOutput output) {
            String reason = DevUiPageContent.failure("databases", "Databases", new IllegalStateException("container runtime not available"));

            assertThat(reason).isEqualTo("Couldn't load the page 'Databases': container runtime not available");
            assertThat(output).contains("Cannot load the content of the Dev UI page 'databases'")
                    .contains("java.lang.IllegalStateException: container runtime not available");
        }

        @Test
        void failureWithoutMessageIsToldByItsType() {
            String reason = DevUiPageContent.failure("databases", "Databases", new NoClassDefFoundError());

            assertThat(reason).isEqualTo("Couldn't load the page 'Databases': java.lang.NoClassDefFoundError");
        }

    }

    private static MockHttpServletRequest request() {
        return new MockHttpServletRequest("GET", "/a/dev/api/pages/any");
    }

}
