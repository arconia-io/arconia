package io.arconia.dev.ui.server.frontend;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;

import io.arconia.dev.ui.api.ActionItem;
import io.arconia.dev.ui.api.BadgeEmphasis;
import io.arconia.dev.ui.api.Card;
import io.arconia.dev.ui.api.CardsPage;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.LinkItem;
import io.arconia.dev.ui.api.LogItem;
import io.arconia.dev.ui.api.MappingItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.api.Tag;

@EnableAutoConfiguration(excludeName = "org.springframework.boot.jetty.autoconfigure.servlet.JettyServletWebServerAutoConfiguration")
class FrontendTestApplication {

    @Bean
    ServerLog serverLog() {
        return new ServerLog();
    }

    @Bean
    CardsPage servicesPage(ServerLog serverLog) {
        return CardsPage.builder()
                .id("services")
                .title("Services")
                .cards(() -> List.of(Card.builder()
                        .id("catalog")
                        .title("Catalog")
                        .description("The catalog of the shop.")
                        .status(Status.success("Running"))
                        .tags(new Tag("Shared", "Other applications use the catalog too."))
                        .propertiesPrefix("server")
                        .items(InfoItem.of("Port", "8081"),
                                InfoItem.builder().label("Cache manager").values(List.of("cacheManager", "ConcurrentMapCacheManagerOfTheCatalog")).code(true).build(),
                                MappingItem.builder().label("Ports").mapping("5432", "54321").mapping("8080", "8080")
                                        .description("The ports of the catalog, each with the port of this machine.").build(),
                                MappingItem.builder().label("Listeners").mapping("9001", "59001").mapping("9002", "59002")
                                        .mapping("9003", "59003").mapping("9004", "59004").mapping("9005", "59005")
                                        .mapping("9006", "59006").mapping("9007", "59007").mapping("9008", "59008")
                                        .collapseAfter(3).build(),
                                LinkItem.of("Console", "https://catalog.example.com"),
                                LinkItem.of("Dashboards", "https://catalog.example.com/dashboards", "chart-spline"),
                                LogItem.of("Access log", FrontendTestApplication::accessLog),
                                LogItem.of("Server log", serverLog::follow),
                                LogItem.of("Audit log", lines -> {
                                    throw new IllegalStateException("The audit trail is offline");
                                }))
                        .build()))
                .build();
    }

    /**
     * A log that ends after a few lines.
     */
    private static void accessLog(Consumer<String> lines) {
        lines.accept("GET /orders 200");
        lines.accept("GET /orders/42 404");
        lines.accept("See the guide at https://shop.example.com/guide.");
        lines.accept("Console at http://localhost:8001/console and http://127.0.0.1:8001");
    }

    @Bean
    Settings settings() {
        return new Settings();
    }

    @Bean
    TablePage settingsPage(Settings settings) {
        return TablePage.builder()
                .id("settings")
                .title("Settings")
                .columns("Name", "Value", "Kind")
                .filterColumn("Kind")
                .rows(settings::rows)
                .build();
    }

    @Bean
    Catalog catalog() {
        return new Catalog();
    }

    @Bean
    DevUiModule catalogModule(Catalog catalog) {
        return DevUiModule.builder()
                .id("catalog")
                .title("Catalog")
                .description("The products of the shop.")
                .icon("book-open")
                .documentation("https://docs.example.com/catalog")
                .propertiesPrefix("server")
                .library("Spring Boot", SpringApplication.class)
                .library("Shop", FrontendTestApplication.class)
                .status(() -> Status.success("Open"))
                .items(() -> List.of(
                        InfoItem.of("In stock", String.valueOf(catalog.inStock())),
                        LinkItem.of("Storefront", "https://shop.example.com"),
                        ActionItem.builder().label("Restock").action("restock").message("The catalog was restocked").build(),
                        ActionItem.of("Audit", "audit"),
                        ActionItem.builder().label("Empty").action("empty").message("The catalog was emptied")
                                .confirmation("This removes the stock of every product. It cannot be undone.").build()))
                .action("restock", catalog::restock)
                .action("empty", catalog::empty)
                .action("audit", () -> {
                    throw new IllegalStateException("The audit trail is offline");
                })
                .page(TablePage.builder()
                        .id("products")
                        .title("Products")
                        .columns("Product", "Stock", "Action")
                        .rows(catalog::rows)
                        .action("sell-out", (product, value) -> catalog.sellOut(product))
                        .build(), () -> Catalog.PRODUCTS.size())
                .page(TablePage.builder()
                        .id("suppliers")
                        .title("Suppliers")
                        .columns("Supplier", "Country")
                        .rows(() -> List.of(TableRow.builder().id("acme").cells("Acme", "Italy").build()))
                        .build())
                .build();
    }

    /**
     * A module that fails to load, next to one that loads.
     */
    @Bean
    DevUiModule paymentsModule() {
        return DevUiModule.builder()
                .id("payments")
                .title("Payments")
                .items(() -> {
                    throw new IllegalStateException("The payment provider is unreachable");
                })
                .build();
    }

    /**
     * The products of the shop and how many of each are in stock, which the catalog module shows
     * and changes. Gift cards cannot sell out, so that a test can see a row button being refused.
     */
    static class Catalog {

        static final List<String> PRODUCTS = List.of("chair", "gift-card", "table");

        private static final int FULL_STOCK = 10;

        private final Map<String, Integer> stock = new ConcurrentHashMap<>();

        Catalog() {
            restock();
        }

        List<TableRow> rows() {
            return PRODUCTS.stream()
                    .map(product -> TableRow.builder()
                            .id(product)
                            .cells(List.of(TableCell.text(product), TableCell.text(String.valueOf(this.stock.get(product))),
                                    TableCell.button("sell-out", "Sell out")))
                            .build())
                    .toList();
        }

        void sellOut(String product) {
            if (product.equals("gift-card")) {
                throw new IllegalArgumentException("Gift cards cannot sell out");
            }
            this.stock.put(product, 0);
        }

        void empty() {
            PRODUCTS.forEach(product -> this.stock.put(product, 0));
        }

        void restock() {
            PRODUCTS.forEach(product -> this.stock.put(product, FULL_STOCK));
        }

        int inStock() {
            return this.stock.values().stream().mapToInt(Integer::intValue).sum();
        }

    }

    @Bean
    Features features() {
        return new Features();
    }

    /**
     * A table with a column of numbers above nine, not in numeric order.
     */
    @Bean
    TablePage queuePage() {
        return TablePage.builder()
                .id("queue")
                .title("Queue")
                .columns("Order", "Position")
                .rows(() -> Stream.of(10, 2, 1, 12, 9, 11, 3)
                        .map(position -> TableRow.builder().id("order-" + position).cells("order-" + position, String.valueOf(position)).build())
                        .toList())
                .build();
    }

    /**
     * A table with the display-only kinds of cells: a link and a badge.
     */
    @Bean
    TablePage endpointsPage() {
        return TablePage.builder()
                .id("endpoints")
                .title("Endpoints")
                .columns("Path", "Method", "Handler")
                .copyColumn("Handler")
                .rows(() -> List.of(
                        TableRow.builder().id("orders")
                                .cells(List.of(TableCell.link("/orders", "/orders"), TableCell.badge("GET", BadgeEmphasis.LOW),
                                        TableCell.code("OrdersController#orders")))
                                .details(List.of(InfoItem.of("Produces", "application/json")))
                                .build(),
                        TableRow.builder().id("cancel")
                                .cells(List.of(TableCell.text("/orders/{id}"), TableCell.badge("DELETE", BadgeEmphasis.HIGHEST),
                                        TableCell.text("OrdersController#cancel")))
                                .build(),
                        TableRow.builder().id("status")
                                .cells(List.of(TableCell.text("/status"), TableCell.badge("Any"), TableCell.text("StatusController#status")))
                                .build()))
                .build();
    }

    @Bean
    TablePage featuresPage(Features features) {
        return TablePage.builder()
                .id("features")
                .title("Features")
                .columns("Feature", "State", "Switch")
                .rows(features::rows)
                .action("switch", features::turn)
                .build();
    }

    /**
     * The features of the shop, which the developer turns on and off with a choice. Payments
     * cannot be turned off, so that a test can see a choice being rejected. A test can also
     * freeze the features, so that a choice is accepted and changes nothing, as when something
     * else in the application decides.
     */
    static class Features {

        private static final List<String> NAMES = List.of("payments", "search");

        private static final List<String> SWITCH = List.of("On", "Off");

        private final Set<String> on = new CopyOnWriteArraySet<>(List.of("payments"));

        private volatile boolean frozen;

        List<TableRow> rows() {
            return NAMES.stream()
                    .map(name -> TableRow.builder()
                            .id(name)
                            .cells(List.of(TableCell.text(name),
                                    TableCell.status(isOn(name) ? Status.success("Enabled") : Status.neutral("Disabled")),
                                    TableCell.choice("switch", isOn(name) ? "On" : "Off", SWITCH)))
                            .details(List.of(InfoItem.of("Owner", "The shop team")))
                            .build())
                    .toList();
        }

        void turn(String name, String value) {
            if (name.equals("payments")) {
                throw new IllegalArgumentException("Payments cannot be turned off from here");
            }
            if (this.frozen) {
                return;
            }
            if (value.equals("On")) {
                this.on.add(name);
            } else {
                this.on.remove(name);
            }
        }

        boolean isOn(String name) {
            return this.on.contains(name);
        }

        void freeze() {
            this.frozen = true;
        }

        void reset() {
            this.frozen = false;
            this.on.retainAll(List.of("payments"));
        }

    }

    /**
     * The rows of the settings table, of three kinds. A test can remove the rows of one kind, as a
     * change to the application would, and put them back.
     */
    static class Settings {

        static final List<TableRow> ROWS = List.of(
                row("catalog.url", TableCell.text("https://catalog.example.com"), "Service"),
                row("catalog.password", TableCell.secret("hunter2"), "Credential"),
                row("orders.url", TableCell.text("https://orders.example.com"), "Service"),
                row("orders.token", TableCell.secret("s3cr3t-token"), "Credential"),
                row("orders.retries", TableCell.text("3"), "Tuning"));

        private final Set<String> removedKinds = new CopyOnWriteArraySet<>();

        List<TableRow> rows() {
            return ROWS.stream().filter(row -> !this.removedKinds.contains(row.getCells().get(2).text())).toList();
        }

        void remove(String kind) {
            this.removedKinds.add(kind);
        }

        void reset() {
            this.removedKinds.clear();
        }

        private static TableRow row(String name, TableCell value, String kind) {
            return TableRow.builder()
                    .id(name)
                    .cells(List.of(TableCell.text(name), value, TableCell.text(kind)))
                    .description("A setting of the shop.")
                    .details(List.of(InfoItem.builder().label("Source").value("application.properties").icon("file").build()))
                    .build();
        }

    }

    /**
     * A log that keeps going until nobody watches it anymore, and reports how many viewers it has.
     * After its first lines, it writes the lines a test asks for to every viewer. A viewer whose
     * browser has gone only stops when it next gets a line, so it must not take a line from the
     * others.
     */
    static class ServerLog {

        private final Set<BlockingQueue<String>> viewers = ConcurrentHashMap.newKeySet();

        void follow(Consumer<String> lines) throws InterruptedException {
            BlockingQueue<String> next = new LinkedBlockingQueue<>();
            this.viewers.add(next);
            try {
                lines.accept("Server started");
                lines.accept("Connection error on port 8081");
                lines.accept("Request handled");
                while (true) {
                    lines.accept(next.take());
                }
            } finally {
                this.viewers.remove(next);
            }
        }

        void write(String line) {
            this.viewers.forEach(next -> next.add(line));
        }

        int viewers() {
            return this.viewers.size();
        }

    }

}
