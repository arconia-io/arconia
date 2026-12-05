package io.arconia.dev.ui.modules;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.json.BasicJsonTester;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.boot.web.servlet.DelegatingFilterProxyRegistrationBean;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.cache.CacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;

import io.arconia.core.bootstrap.BootstrapMode;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for the modules in a running application with the Dev UI. They cover what
 * needs a web server and the whole application: the modules that apply are listed and served
 * over HTTP, their actions work, and the pages that read the web server show what it has
 * registered. What each module shows is covered by the tests of the module.
 * <p>
 * The application has the entities and repositories of the packages next to this class, which
 * Spring Boot finds from its package. It doesn't scan for components, so the configurations of
 * the other tests stay out of it.
 */
class DevUiModulesIT {

    private static final BasicJsonTester json = new BasicJsonTester(DevUiModulesIT.class);

    private static final HttpClient httpClient = HttpClient.newHttpClient();

    private static ConfigurableApplicationContext context;

    private static int port;

    @BeforeAll
    static void startApplication() throws IOException {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, "dev");
        try {
            context = new SpringApplicationBuilder(TestApplication.class).properties("server.port=0", "spring.flyway.locations=classpath:db/flyway-tests",
                            // The tests have no Redis server. The application connects to a port where
                            // nothing listens, even on a machine that runs Redis.
                            "spring.data.redis.port=" + unusedPort(),
                            // The sessions are stored in the database, not in Redis.
                            "spring.autoconfigure.exclude=org.springframework.boot.session.data.redis.autoconfigure.SessionDataRedisAutoConfiguration").run();
        } finally {
            System.clearProperty(BootstrapMode.SYSTEM_PROPERTY);
        }
        port = ((WebServerApplicationContext) context).getWebServer().getPort();
    }

    @AfterAll
    static void stopApplication() {
        context.close();
    }

    /**
     * The modules are listed in the order of their auto-configurations, and each loads without
     * an error.
     */
    @Test
    void modulesAreListedAfterTheOverview() throws Exception {
        assertThat(json.from(get("/api/pages").body())).extractingJsonPathStringValue("$.navigation[1].page.id").isEqualTo("modules");
        assertThat(json.from(get("/api/pages/modules").body())).extractingJsonPathArrayValue("$.modules[*].title")
                .containsExactly("Spring Boot", "Actuator", "Cache", "Flyway", "Health", "JDBC", "JPA", "Neo4j", "Spring Data JDBC", "Spring Data JPA", "Spring Data Neo4j", "Spring Data Redis",
                        "Spring Session", "Spring Web MVC", "Web Server");
        List<String> errors = JsonPath.read(get("/api/pages/modules").body(), "$.modules[*].error");
        assertThat(errors).isEmpty();
    }

    @Test
    void everyPageOfEveryModuleIsServed() throws Exception {
        String modules = get("/api/pages/modules").body();
        List<Map<String, Object>> found = JsonPath.read(modules, "$.modules[*]");

        assertThat(found).allSatisfy(module -> {
            List<String> pages = JsonPath.read(module, "$.pages[*].id");
            for (String page : pages) {
                HttpResponse<String> response = get("/api/modules/%s/pages/%s".formatted(module.get("id"), page));
                assertThat(response.statusCode()).as("%s/%s", module.get("id"), page).isEqualTo(200);
            }
        });
    }

    /**
     * Spring Boot registers the package of the application, so its beans are told apart from
     * the ones of its libraries, and the auto-configurations show what Spring Boot decided.
     */
    @Test
    void springBootModuleShowsTheBeansAndTheAutoConfigurationsOfTheApplication() throws Exception {
        HttpResponse<String> beans = get("/api/modules/spring-boot/pages/beans");
        HttpResponse<String> autoConfigurations = get("/api/modules/spring-boot/pages/auto-configurations");

        assertThat(json.from(beans.body())).extractingJsonPathArrayValue("$.page.table.rows[?(@.id == 'shopCaches')].cells[2].text")
                .containsExactly("Application");
        assertThat(json.from(beans.body())).extractingJsonPathArrayValue("$.page.table.rows[?(@.id == 'dispatcherServlet')].cells[2].text")
                .containsExactly("Library");
        assertThat(json.from(autoConfigurations.body()))
                .extractingJsonPathArrayValue("$.page.table.rows[?(@.cells[0].text == 'DevUiAutoConfiguration')].cells[1].text")
                .containsExactly("Matched");
    }

    @Test
    void cacheModuleClearsACacheWhenAsked() throws Exception {
        CacheManager cacheManager = context.getBean(CacheManager.class);
        cacheManager.getCache("products").put(1, "Chair");
        cacheManager.getCache("orders").put(42, "Two chairs");

        HttpResponse<String> caches = get("/api/modules/cache/pages/caches");
        HttpResponse<String> cleared = post("/api/modules/cache/pages/caches/actions/clear", """
                { "target": "shopCaches/products", "value": "" }
                """);

        assertThat(json.from(caches.body())).extractingJsonPathArrayValue("$.page.table.rows[*].id")
                .containsExactly("shopCaches/orders", "shopCaches/products");
        assertThat(cleared.statusCode()).isEqualTo(204);
        assertThat(cacheManager.getCache("products").get(1)).isNull();
        assertThat(cacheManager.getCache("orders").get(42)).isNotNull();
    }

    @Test
    void flywayModuleShowsTheStateOfTheMigrations() throws Exception {
        String modules = get("/api/pages/modules").body();
        List<String> statuses = JsonPath.read(modules, "$.modules[?(@.id == 'flyway')].status.text");
        HttpResponse<String> versioned = get("/api/modules/flyway/pages/versioned-migrations");

        assertThat(statuses).containsExactly("Up to date");
        assertThat(json.from(versioned.body())).extractingJsonPathArrayValue("$.page.table.rows[*].cells[3].type").containsOnly("status");
    }

    /**
     * The database is shown once, by the JDBC module, and not by the modules that build on it.
     */
    @Test
    void dataSourceIsShownOnceByTheJdbcModule() throws Exception {
        String modules = get("/api/pages/modules").body();
        List<String> labels = JsonPath.read(modules, "$.modules[?(@.id == 'jdbc')].items[*].label");
        List<String> others = JsonPath.read(modules, "$.modules[?(@.id in ['jpa', 'spring-data-jdbc', 'spring-data-jpa'])].items[*].label");

        assertThat(labels).contains("Database", "URL");
        assertThat(others).doesNotContain("Database", "URL", "User", "Connection pool");
    }

    @Test
    void springSessionModuleShowsWhereTheSessionsAreKept() throws Exception {
        String modules = get("/api/pages/modules").body();
        List<String> labels = JsonPath.read(modules, "$.modules[?(@.id == 'spring-session')].items[*].label");
        List<String> values = JsonPath.read(modules, "$.modules[?(@.id == 'spring-session')].items[*].values[0]");

        // Without its own timeout, Spring Session uses the session timeout of the web server,
        // which is half an hour by default.
        assertThat(labels).containsExactly("Store", "Timeout", "Table", "Flush mode");
        assertThat(values).containsExactly("JDBC", "30 minutes", "SPRING_SESSION", "On save");
    }

    @Test
    void webServerModuleShowsWhereTheApplicationIsReached() throws Exception {
        String modules = get("/api/pages/modules").body();
        List<String> labels = JsonPath.read(modules, "$.modules[?(@.id == 'web-server')].items[*].label");
        List<String> values = JsonPath.read(modules, "$.modules[?(@.id == 'web-server')].items[*].values[0]");
        List<String> pages = JsonPath.read(modules, "$.modules[?(@.id == 'web-server')].pages[*].id");
        assertThat(labels).containsExactly("Server", "Protocol", "Port", "Context path");
        assertThat(values).containsExactly("Apache Tomcat", "HTTP", String.valueOf(port), "/");
        // The version of the server is listed with the versions of the card, as for the other modules.
        List<String> libraries = JsonPath.read(modules, "$.modules[?(@.id == 'web-server')].libraries[*].name");
        List<String> versions = JsonPath.read(modules, "$.modules[?(@.id == 'web-server')].libraries[*].version");
        assertThat(libraries).containsExactly("Apache Tomcat");
        assertThat(versions).singleElement().asString().matches("\\d+\\.\\d+.*");
        assertThat(pages).containsExactly("filters", "servlets");
    }

    @Test
    void filtersAreListedInTheOrderARequestGoesThroughThem() throws Exception {
        HttpResponse<String> filters = get("/api/modules/web-server/pages/filters");

        List<String> names = JsonPath.read(filters.body(), "$.page.table.rows[*].id");
        assertThat(names).containsSubsequence("arconiaDevUiFilter", "tenantFilter", "quotaFilter", "auditFilter");
        // Each filter shows its position, so the order is visible and the table can be sorted by it again.
        List<String> positions = JsonPath.read(filters.body(), "$.page.table.rows[*].cells[0].text");
        assertThat(positions).containsExactlyElementsOf(IntStream.rangeClosed(1, names.size()).mapToObj(String::valueOf).toList());
        assertThat(json.from(filters.body())).extractingJsonPathArrayValue("$.page.table.rows[*].cells[0].type").containsOnly("badge");
        assertThat(texts(filters, "tenantFilter")).endsWith("tenantFilter", "DevUiModulesIT.TenantFilter", "/products/*", "Application");
        assertThat(texts(filters, "auditFilter")).endsWith("auditFilter", "DevUiModulesIT.AuditFilter", "/*", "Application");
        assertThat(texts(filters, "arconiaDevUiFilter")).endsWith("arconiaDevUiFilter", "DevUiFilter", "/a/dev/*", "Library");
        assertThat(detail(filters, "tenantFilter", "Order")).containsExactly("-200");
        // The order of a filter bean comes from its class. Spring Boot doesn't read an order
        // declared on the method that defines the bean.
        assertThat(detail(filters, "auditFilter", "Order")).containsExactly("Lowest precedence");
        // A filter that delegates to a bean is shown under the class of that bean.
        assertThat(texts(filters, "quotaFilter")).endsWith("quotaFilter", "DevUiModulesIT.QuotaFilter", "/*", "Application");
        assertThat(detail(filters, "quotaFilter", "Order")).containsExactly("-100");
        assertThat(detail(filters, "quotaFilter", "Class")).containsExactly(QuotaFilter.class.getName());
        assertThat(detail(filters, "arconiaDevUiFilter", "Order")).containsExactly("Highest precedence + 10");
        assertThat(detail(filters, "tenantFilter", "Class")).containsExactly(TenantFilter.class.getName());
    }

    @Test
    void servletsAreListedWithThePathsTheyAnswer() throws Exception {
        HttpResponse<String> servlets = get("/api/modules/web-server/pages/servlets");

        assertThat(texts(servlets, "dispatcherServlet")).containsExactly("dispatcherServlet", "DispatcherServlet", "/", "Library");
        assertThat(texts(servlets, "arconiaDevUiServlet")).containsExactly("arconiaDevUiServlet", "DevUiServlet", "/a/dev/*", "Library");
        assertThat(detail(servlets, "dispatcherServlet", "Class")).containsExactly("org.springframework.web.servlet.DispatcherServlet");
    }

    @Test
    void healthModuleShowsTheHealthOfTheApplication() throws Exception {
        String modules = get("/api/pages/modules").body();
        List<String> pages = JsonPath.read(modules, "$.modules[?(@.id == 'health')].pages[*].id");
        List<String> labels = JsonPath.read(modules, "$.modules[?(@.id == 'health')].items[*].label");
        HttpResponse<String> components = get("/api/modules/health/pages/components");

        assertThat(json.from(get("/api/pages").body())).extractingJsonPathArrayValue("$.navigation[*].page.id").doesNotContain("health");
        assertThat(pages).containsExactly("components");
        // The application connects to Redis, and nothing answers. Spring Boot registers the
        // Redis health check separately from the others, and it still counts for the health of
        // the application.
        List<String> status = JsonPath.read(modules, "$.modules[?(@.id == 'health')].status.text");
        assertThat(status).containsExactly("Down");
        assertThat(labels).containsExactly("Health checks", "Not working");
        assertThat(texts(components, "redis")).startsWith("Redis", "Down");
        assertThat(texts(components, "ping")).startsWith("Ping", "Up");
        assertThat(texts(components, "diskSpace")).first().isEqualTo("Disk space");
    }

    private static List<String> detail(HttpResponse<String> page, String rowId, String label) {
        List<List<String>> values = JsonPath.read(page.body(),
                "$.page.table.rows[?(@.id == '%s')].details[?(@.label == '%s')].values".formatted(rowId, label));
        return values.isEmpty() ? List.of() : values.getFirst();
    }

    private static List<String> texts(HttpResponse<String> page, String rowId) {
        return JsonPath.read(page.body(), "$.page.table.rows[?(@.id == '%s')].cells[*].text".formatted(rowId));
    }

    private static HttpResponse<String> get(String path) throws Exception {
        return httpClient.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/a/dev" + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(String path, String content) throws Exception {
        return httpClient.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/a/dev" + path))
                .POST(HttpRequest.BodyPublishers.ofString(content))
                .header("Content-Type", "application/json")
                .header("Arconia-Dev-UI", "1")
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private static int unusedPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {

        @Bean
        CacheManager shopCaches() {
            return new ConcurrentMapCacheManager("products", "orders");
        }

        @Bean
        @Order(5)
        Filter auditFilter() {
            return new AuditFilter();
        }

        @Bean
        QuotaFilter quotaFilter() {
            return new QuotaFilter();
        }

        @Bean
        DelegatingFilterProxyRegistrationBean quotaFilterRegistration() {
            DelegatingFilterProxyRegistrationBean registration = new DelegatingFilterProxyRegistrationBean("quotaFilter");
            registration.setOrder(-100);
            return registration;
        }

        @Bean
        FilterRegistrationBean<TenantFilter> tenantFilter() {
            FilterRegistrationBean<TenantFilter> registration = new FilterRegistrationBean<>(new TenantFilter());
            registration.addUrlPatterns("/products/*");
            registration.setOrder(-200);
            return registration;
        }

    }

    static class AuditFilter implements Filter {

        @Override
        public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
            chain.doFilter(request, response);
        }

    }

    static class QuotaFilter implements Filter {

        @Override
        public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
            chain.doFilter(request, response);
        }

    }

    static class TenantFilter implements Filter {

        @Override
        public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain) throws IOException, ServletException {
            chain.doFilter(request, response);
        }

    }

}
