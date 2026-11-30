package io.arconia.dev.ui.server;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.function.Supplier;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletResponse;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.json.BasicJsonTester;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.http.server.observation.ServerRequestObservationContext;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import io.arconia.core.bootstrap.BootstrapMode;
import io.arconia.dev.ui.api.Card;
import io.arconia.dev.ui.api.CardsPage;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.LogItem;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for the Dev UI on a Servlet web server, in a Spring MVC application
 * with its own static resources and a custom context path, secured with Spring Security.
 */
class DevUiIT {

    private static final HttpClient httpClient = HttpClient.newHttpClient();

    private static final String TOMCAT_AUTO_CONFIGURATION = "org.springframework.boot.tomcat.autoconfigure.servlet.TomcatServletWebServerAutoConfiguration";

    private static final String JETTY_AUTO_CONFIGURATION = "org.springframework.boot.jetty.autoconfigure.servlet.JettyServletWebServerAutoConfiguration";

    private static final String SECURITY_USER = "spring.security.user.name=user";

    private static final String SECURITY_PASSWORD = "spring.security.user.password=secret";

    private static final String CREDENTIALS = "Basic " + Base64.getEncoder().encodeToString("user:secret".getBytes(StandardCharsets.UTF_8));

    private static final BasicJsonTester json = new BasicJsonTester(DevUiIT.class);

    private static ConfigurableApplicationContext context;

    private static int port;

    @BeforeAll
    static void startApplication() {
        context = run(new SpringApplicationBuilder(TestApplication.class, BrokenPageConfiguration.class)
                .properties("server.port=0", "server.servlet.context-path=/app", SECURITY_USER, SECURITY_PASSWORD));
        port = port(context);
    }

    @AfterAll
    static void stopApplication() {
        context.close();
    }

    @ParameterizedTest
    @ValueSource(strings = { "localhost", "127.0.0.1" })
    void shellIsServedUnderTheContextPath(String host) throws Exception {
        HttpResponse<String> response = get(host, "/app/a/dev/", null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("text/html;charset=UTF-8");
        assertThat(response.body()).contains("<title>TestApplication · Arconia Dev UI</title>");
    }

    @ParameterizedTest
    @ValueSource(strings = { "/app/a/dev/static/app/app.js", "/app/a/dev/_static/lit/3.3.3/index.js" })
    void scriptIsServedForTheBrowserToLoadAsModule(String path) throws Exception {
        HttpResponse<String> response = get("localhost", path, null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("text/javascript;charset=UTF-8");
    }

    @Test
    void requestFromTheDevUiItselfIsAccepted() throws Exception {
        HttpResponse<String> response = get("localhost", "/app/a/dev/", "http://localhost:" + port);

        assertThat(response.statusCode()).isEqualTo(200);
    }

    @ParameterizedTest
    @ValueSource(strings = { "/app/a/dev/", "/app/a/dev/api/pages", "/app/a/dev/api/pages/overview", "/app/a/dev/api/logs" })
    void requestFromAnotherWebsiteIsForbidden(String path) throws Exception {
        HttpResponse<String> fromAnotherWebsite = get("localhost", path, "https://evil.example.com");
        HttpResponse<String> fromAnotherApplication = get("localhost", path, "http://localhost:3000");

        assertThat(fromAnotherWebsite.statusCode()).isEqualTo(403);
        assertThat(fromAnotherApplication.statusCode()).isEqualTo(403);
        assertThat(fromAnotherWebsite.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
    }

    @Test
    void corsFilterOfTheApplicationDoesNotOpenTheDevUiToOtherOrigins() throws Exception {
        try (ConfigurableApplicationContext otherContext = run(new SpringApplicationBuilder(TestApplication.class, OpenCorsConfiguration.class)
                .properties("server.port=0", SECURITY_USER, SECURITY_PASSWORD))) {
            int otherPort = port(otherContext);
            URI restart = URI.create("http://localhost:" + otherPort + "/a/dev/api/actions/restart");
            HttpRequest.Builder preflight = HttpRequest.newBuilder(restart)
                    .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                    .header("Access-Control-Request-Method", "POST")
                    .header("Access-Control-Request-Headers", "arconia-dev-ui");
            Supplier<HttpRequest.Builder> write = () -> HttpRequest.newBuilder(restart).POST(HttpRequest.BodyPublishers.noBody())
                    .header("Arconia-Dev-UI", "1");

            // The CORS filter of the application answers the preflight request of the browser.
            assertThat(send(preflight, "https://evil.example.com").headers().firstValue("Access-Control-Allow-Headers"))
                    .hasValue("arconia-dev-ui");
            assertThat(get("localhost", otherPort, "/a/dev/api/pages/environment", "https://evil.example.com").statusCode()).isEqualTo(403);
            assertThat(send(write.get(), "https://evil.example.com").statusCode()).isEqualTo(403);
            // The pages of the Dev UI itself are not affected.
            assertThat(get("localhost", otherPort, "/a/dev/api/pages/environment", "http://localhost:" + otherPort).statusCode())
                    .isEqualTo(200);
            assertThat(send(write.get(), "http://localhost:" + otherPort).statusCode()).isEqualTo(409);
        }
    }

    @Test
    void unknownAddressIsAnsweredByTheDevUiItself() throws Exception {
        HttpResponse<String> page = get("localhost", "/app/a/dev/unknown", null);
        HttpResponse<String> file = get("localhost", "/app/a/dev/unknown.js", null);

        assertThat(page.statusCode()).isEqualTo(404);
        assertThat(page.body()).contains("<arconia-dev-ui");
        assertThat(file.statusCode()).isEqualTo(404);
        assertThat(file.body()).isEqualTo("Not Found");
    }

    @Test
    void contributedPageIsListedByTheApi() throws Exception {
        HttpResponse<String> response = get("localhost", "/app/a/dev/api/pages", null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
        assertThat(json.from(response.body())).isStrictlyEqualToJson("""
                {
                  "navigation": [
                    { "page": { "id": "overview", "title": "Overview", "type": "overview", "icon": "house" } },
                    { "page": { "id": "broken", "title": "Broken", "type": "cards", "icon": "layout-grid" } },
                    { "page": { "id": "greetings", "title": "Greetings", "type": "cards", "icon": "layout-grid" } },
                    {
                      "section": { "id": "configuration", "title": "Configuration", "icon": "sliders-horizontal" },
                      "pages": [
                        { "id": "properties", "title": "Properties", "type": "table", "icon": "file-sliders" },
                        { "id": "environment", "title": "Environment", "type": "table", "icon": "gallery-vertical-end" },
                        { "id": "loggers", "title": "Loggers", "type": "table", "icon": "logs" }
                      ]
                    }
                  ]
                }
                """);
    }

    @Test
    void overviewOfTheApplicationIsServedByTheApi() throws Exception {
        HttpResponse<String> response = get("localhost", "/app/a/dev/api/pages/overview", null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json.from(response.body())).extractingJsonPathStringValue("$.application.name").isEqualTo("TestApplication");
        assertThat(json.from(response.body())).extractingJsonPathArrayValue("$.application.facts[*].value").contains(String.valueOf(port));
        // The web server details in the overview come from the request that loads it.
        assertThat(json.from(response.body())).extractingJsonPathArrayValue("$.cards[1].items[?(@.label == 'Port')].values[0]")
                .containsExactly(String.valueOf(port));
    }

    @Test
    void configurationOfTheApplicationIsServedByTheApi() throws Exception {
        HttpResponse<String> response = get("localhost", "/app/a/dev/api/pages/properties", null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json.from(response.body()))
                .extractingJsonPathArrayValue("$.table.rows[?(@.id == 'server.servlet.context-path')].cells[*].text")
                .containsExactly("server.servlet.context-path", "/app", "Set", "defaultProperties");
        assertThat(json.from(response.body()))
                .extractingJsonPathArrayValue("$.table.rows[?(@.id == 'server.tomcat.threads.max')].cells[*].text")
                .containsExactly("server.tomcat.threads.max", "200", "Default", "");
        assertThat(json.from(response.body()))
                .extractingJsonPathArrayValue("$.table.rows[?(@.id == 'server.tomcat.threads.max')].description")
                .containsExactly("Maximum amount of worker threads. Doesn't have an effect if virtual threads are enabled.");
    }

    @Test
    void contributedPageIsServedByTheApi() throws Exception {
        HttpResponse<String> response = get("localhost", "/app/a/dev/api/pages/greetings", null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(json.from(response.body())).isStrictlyEqualToJson("""
                {
                  "id": "greetings",
                  "title": "Greetings",
                  "type": "cards",
                  "icon": "layout-grid",
                  "cards": [
                    {
                      "id": "hello",
                      "title": "Hello",
                      "items": [
                        { "type": "info", "label": "Language", "values": [ "English" ] },
                        { "type": "log", "label": "Logs" },
                        { "type": "log", "label": "Endless" }
                      ]
                    }
                  ]
                }
                """);
    }

    @Test
    void logIsStreamedUntilItEnds() throws Exception {
        HttpResponse<String> response = get("localhost", "/app/a/dev/api/pages/greetings/logs?card=hello&item=Logs", null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("text/event-stream;charset=UTF-8");
        assertThat(response.body()).isEqualTo("""
                data: Hello, world

                event: end
                data:

                """);
    }

    @Test
    void requestThatChangesSomethingIsOnlyAcceptedFromTheDevUiItself() throws Exception {
        URI restart = URI.create("http://localhost:" + port + "/app/a/dev/api/actions/restart");
        HttpRequest.Builder fromTheDevUi = HttpRequest.newBuilder(restart).POST(HttpRequest.BodyPublishers.noBody())
                .header("Arconia-Dev-UI", "1");
        HttpRequest.Builder withoutHeader = HttpRequest.newBuilder(restart).POST(HttpRequest.BodyPublishers.noBody());

        // Spring Boot DevTools is not on the class path in this test, so an accepted request gets a
        // response saying that the restart is not possible.
        assertThat(send(fromTheDevUi, "http://localhost:" + port).statusCode()).isEqualTo(409);
        assertThat(send(withoutHeader, "http://localhost:" + port).statusCode()).isEqualTo(403);
        assertThat(send(withoutHeader, "https://evil.example.com").statusCode()).isEqualTo(403);
    }

    @Test
    void browserAskingWhetherAnotherWebsiteMayAddTheHeaderOfTheDevUiGetsNoPermission() throws Exception {
        HttpRequest.Builder preflight = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/app/a/dev/api/actions/restart"))
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "arconia-dev-ui");

        HttpResponse<String> response = send(preflight, "http://localhost:3000");

        assertThat(response.statusCode()).isGreaterThanOrEqualTo(400);
        assertThat(response.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();
        assertThat(response.headers().firstValue("Access-Control-Allow-Headers")).isEmpty();
    }

    @Test
    void logsOfTheApplicationAreStreamedFromItsStart() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/app/a/dev/api/logs")).GET().build();
        HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
            assertThat(response.headers().firstValue("Content-Type")).hasValue("text/event-stream;charset=UTF-8");
            String firstLine = reader.readLine();
            assertThat(firstLine).startsWith("data: {\"time\":").contains("\"level\":\"INFO\"").contains("\"marker\":false");
        }
        assertThat(get("localhost", "/app/a/dev/", null).body()).contains("application-logs=\"true\"");
    }

    /**
     * A graceful shutdown waits up to 30 seconds for the requests in progress, and an open log is
     * one that never ends by itself.
     */
    @Test
    void openLogDoesNotDelayTheShutdownOfTheApplication() throws Exception {
        try (ConfigurableApplicationContext otherContext = run(new SpringApplicationBuilder(TestApplication.class)
                .properties("server.port=0", "server.shutdown=graceful"))) {
            int otherPort = port(otherContext);
            HttpRequest request = HttpRequest.newBuilder(
                    URI.create("http://localhost:" + otherPort + "/a/dev/api/pages/greetings/logs?card=hello&item=Endless")).build();
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                assertThat(reader.readLine()).isEqualTo("data: still running");

                long start = System.nanoTime();
                otherContext.close();

                assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(15));
            }
        }
    }

    @Test
    void apiErrorIsNotHandledByTheApplication() throws Exception {
        HttpResponse<String> response = get("localhost", "/app/a/dev/api/pages/unknown", null);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(json.from(response.body())).isStrictlyEqualToJson("""
                { "error": { "status": 404, "message": "The page 'unknown' doesn't exist" } }
                """);
    }

    @Test
    void applicationIsSecuredAndTheDevUiIsNot() throws Exception {
        assertThat(get("localhost", "/app/application.txt", null).statusCode()).isEqualTo(401);
        assertThat(get("localhost", "/app/a/dev/", null).statusCode()).isEqualTo(200);
        assertThat(get("localhost", "/app/a/dev/api/pages", null).statusCode()).isEqualTo(200);
        assertThat(get("localhost", "/app/a/dev/static/app/app.js", null).statusCode()).isEqualTo(200);
    }

    @Test
    void staticResourcesOfTheApplicationAreServedBySpringMvc() throws Exception {
        HttpResponse<String> response = getAsUser("localhost", port, "/app/application.txt", null);

        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("Served by the application");
    }

    @Test
    void staticResourcesOfTheApplicationUnderTheDevUiPathAreNotServed() throws Exception {
        HttpResponse<String> response = getAsUser("localhost", port, "/app/a/dev/static/app/application.txt", null);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.body()).isEqualTo("Not Found");
    }

    @Test
    void requestsOutsideTheDevUiPathAreNotFiltered() throws Exception {
        HttpResponse<String> response = getAsUser("localhost", port, "/app/application.txt", "https://evil.example.com");

        assertThat(response.statusCode()).isEqualTo(200);
    }

    @Test
    void servletPathOfSpringMvcDoesNotMoveTheDevUi() throws Exception {
        try (ConfigurableApplicationContext otherContext = run(new SpringApplicationBuilder(TestApplication.class)
                .properties("server.port=0", "spring.mvc.servlet.path=/api", SECURITY_USER, SECURITY_PASSWORD))) {
            int otherPort = port(otherContext);

            assertThat(get("localhost", otherPort, "/a/dev/", null).statusCode()).isEqualTo(200);
            assertThat(get("localhost", otherPort, "/a/dev/static/app/app.js", null).statusCode()).isEqualTo(200);
            assertThat(getAsUser("localhost", otherPort, "/api/application.txt", null).body()).isEqualTo("Served by the application");
            assertThat(getAsUser("localhost", otherPort, "/api/a/dev", null).statusCode()).isEqualTo(404);
            // The endpoints of the application are under the Spring MVC servlet path.
            HttpResponse<String> notFound = send(HttpRequest.newBuilder(URI.create("http://localhost:" + otherPort + "/api/missing")).GET()
                    .header("Authorization", CREDENTIALS)
                    .header("Accept", "text/html"), null);
            assertThat(notFound.body()).contains("<span class=\"methods\">GET</span><a href=\"/api/fail\">/api/fail</a>");
        }
    }

    @Test
    void welcomePageIsShownToBrowserAtTheRootPathInPlaceOfTheWhitelabelErrorPage() throws Exception {
        HttpResponse<String> response = getPageAsUser("/app/");

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("text/html;charset=UTF-8");
        assertThat(response.body())
                .contains("<h1>Your application is up and running</h1>")
                .contains("<span class=\"methods\">GET</span><a href=\"/app/fail\">/fail</a>")
                .contains("<a class=\"dev-ui\" href=\"/app/a/dev/\">Open the Dev UI</a>")
                .doesNotContain("Whitelabel");
    }

    @Test
    void errorPageIsShownToBrowserForRequestThatFails() throws Exception {
        HttpResponse<String> response = getPageAsUser("/app/fail");

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body())
                .contains("<h1>500 Internal Server Error</h1>")
                .contains("<h2>java.lang.IllegalStateException</h2>")
                .contains("<p class=\"message\">The catalog is closed</p>")
                .contains("at io.arconia.dev.ui.server.DevUiIT$FailingController.fail");
    }

    @Test
    void errorIsStillReportedAsJsonToOtherClients() throws Exception {
        HttpResponse<String> response = getAsUser("localhost", port, "/app/missing", null);

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/json");
        assertThat(response.body()).contains("\"status\":404").doesNotContain("<html");
    }

    @Test
    void filtersOfTheApplicationDoNotGetInTheWayOfTheDevUi() throws Exception {
        try (ConfigurableApplicationContext otherContext = run(new SpringApplicationBuilder(TestApplication.class, RejectingConfiguration.class)
                .properties("server.port=0"))) {
            int otherPort = port(otherContext);

            assertThat(get("localhost", otherPort, "/application.txt", null).statusCode()).isEqualTo(403);
            assertThat(get("localhost", otherPort, "/a/dev/", null).statusCode()).isEqualTo(200);
            assertThat(get("localhost", otherPort, "/a/dev/pages/greetings", null).statusCode()).isEqualTo(200);
            assertThat(get("localhost", otherPort, "/a/dev/api/pages/greetings", null).statusCode()).isEqualTo(200);
            assertThat(get("localhost", otherPort, "/a/dev/api/pages/greetings/logs?card=hello&item=Logs", null).body())
                    .startsWith("data: Hello, world");
            assertThat(get("localhost", otherPort, "/a/dev/static/app/app.css", null).statusCode()).isEqualTo(200);
            assertThat(get("localhost", otherPort, "/a/dev/_static/lit/3.3.3/index.js", null).statusCode()).isEqualTo(200);
        }
    }

    /**
     * The port is only known once the web server is ready, here because it is chosen at random.
     */
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void addressOfTheDevUiIsLoggedWhenTheApplicationHasStarted(CapturedOutput output) {
        try (ConfigurableApplicationContext otherContext = run(new SpringApplicationBuilder(TestApplication.class)
                .properties("server.port=0", "server.servlet.context-path=/shop"))) {
            assertThat(output).contains("The Arconia Dev UI is available at http://localhost:" + port(otherContext) + "/shop/a/dev");
        }
    }

    @Test
    void forwardedHeadersCannotMakeAnotherHostPassForTheLocalMachine() throws Exception {
        try (ConfigurableApplicationContext otherContext = run(new SpringApplicationBuilder(TestApplication.class)
                .properties("server.port=0", "server.forward-headers-strategy=framework"))) {
            int otherPort = port(otherContext);

            assertThat(statusLine("localhost", otherPort, "/a/dev/api/pages", "localhost", null)).contains(" 200");
            assertThat(statusLine("localhost", otherPort, "/a/dev/api/pages", "evil.example.com", null)).contains(" 403");
            assertThat(statusLine("localhost", otherPort, "/a/dev/api/pages", "evil.example.com", "X-Forwarded-Host: localhost")).contains(" 403");
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "tomcat", "jetty" })
    void whenTheWebServerAppliesForwardedHeadersThenTheLocalMachineIsStillAccepted(String webServer) throws Exception {
        try (ConfigurableApplicationContext otherContext = run(new SpringApplicationBuilder(application(webServer))
                .properties("server.port=0", "server.forward-headers-strategy=native"))) {
            int otherPort = port(otherContext);

            assertThat(statusLine("127.0.0.1", otherPort, "/a/dev/api/pages", "localhost", null)).contains(" 200");
            if (hasIpv6Loopback()) {
                assertThat(statusLine("::1", otherPort, "/a/dev/api/pages", "localhost", null)).contains(" 200");
            }
            assertThat(statusLine("127.0.0.1", otherPort, "/a/dev/api/pages", "evil.example.com", "X-Forwarded-Host: localhost")).contains(" 403");
            // A request passed on by a proxy or a tunnel on the local machine is still not treated
            // as local.
            assertThat(statusLine("127.0.0.1", otherPort, "/a/dev/api/pages", "localhost", "X-Forwarded-For: 203.0.113.9")).contains(" 403");
            assertThat(statusLine("127.0.0.1", otherPort, "/a/dev/api/pages", "localhost", "X-Forwarded-Proto: https")).contains(" 403");
            assertThat(statusLine("127.0.0.1", otherPort, "/a/dev/api/pages", "localhost", "Forwarded: for=203.0.113.9")).contains(" 403");
        }
    }

    /**
     * The filter of Spring Framework works the same on every web server, so one is enough for it,
     * while each web server applies the headers in its own way. Without forwarded headers, the
     * address simply comes from the connection, which the unit tests of the access cover.
     */
    @ParameterizedTest
    @CsvSource({ "tomcat, framework", "tomcat, native", "jetty, native" })
    void requestThatArrivesFromTheNetworkCannotClaimToComeFromTheLocalMachine(String webServer, String strategy) throws Exception {
        String networkAddress = networkAddress();
        Assumptions.assumeTrue(networkAddress != null, "This machine has no address on a network");
        try (ConfigurableApplicationContext otherContext = run(new SpringApplicationBuilder(application(webServer))
                .properties("server.port=0", "server.forward-headers-strategy=" + strategy))) {
            int otherPort = port(otherContext);

            assertThat(statusLine(networkAddress, otherPort, "/a/dev/api/pages", "localhost", null)).contains(" 403");
            assertThat(statusLine(networkAddress, otherPort, "/a/dev/api/pages", "localhost", "X-Forwarded-For: 127.0.0.1")).contains(" 403");
            assertThat(statusLine(networkAddress, otherPort, "/a/dev/api/pages", "localhost", "Forwarded: for=127.0.0.1")).contains(" 403");
        }
    }

    @Test
    void failureOfContributedPageIsNotHandledByTheApplication() throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/app/a/dev/api/pages/broken"))
                .GET()
                .header("Accept", "text/html");

        HttpResponse<String> response = send(request, null);

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(json.from(response.body())).isStrictlyEqualToJson("""
                { "error": { "status": 500, "message": "Couldn't load the page 'Broken': com/example/Missing" } }
                """);
    }

    @Test
    void requestsToTheDevUiAreLeftOutOfTheObservationsOfTheApplication() throws Exception {
        try (ConfigurableApplicationContext otherContext = run(new SpringApplicationBuilder(TestApplication.class, ObservationConfiguration.class)
                .properties("server.port=0"))) {
            int otherPort = port(otherContext);

            get("localhost", otherPort, "/a/dev/", null);
            get("localhost", otherPort, "/a/dev/api/pages/greetings", null);
            get("localhost", otherPort, "/a/dev/api/pages/greetings/logs?card=hello&item=Logs", null);
            get("localhost", otherPort, "/application.txt", null);

            assertThat(otherContext.getBean(RecordingObservationHandler.class).requests).containsExactly("/application.txt");
        }
    }

    /**
     * Starts an application. The Dev UI only starts in dev mode. The mode is set while the
     * application starts and cleared right after, so that it doesn't reach the other tests that run
     * in the same JVM.
     */
    private static ConfigurableApplicationContext run(SpringApplicationBuilder application) {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, "dev");
        try {
            return application.run();
        } finally {
            System.clearProperty(BootstrapMode.SYSTEM_PROPERTY);
        }
    }

    private static int port(ConfigurableApplicationContext context) {
        return ((WebServerApplicationContext) context).getWebServer().getPort();
    }

    private static String statusLine(String address, int port, String path, String hostHeader, String header) throws Exception {
        try (Socket socket = new Socket(address, port)) {
            String request = "GET " + path + " HTTP/1.1\r\nHost: " + hostHeader + ":" + port + "\r\n"
                    + (header != null ? header + "\r\n" : "")
                    + "Connection: close\r\n\r\n";
            socket.getOutputStream().write(request.getBytes(StandardCharsets.US_ASCII));
            return new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII)).readLine();
        }
    }

    private static Class<?> application(String webServer) {
        return webServer.equals("jetty") ? JettyApplication.class : TestApplication.class;
    }

    private static boolean hasIpv6Loopback() throws Exception {
        for (NetworkInterface networkInterface : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (networkInterface.isUp() && networkInterface.isLoopback()
                    && Collections.list(networkInterface.getInetAddresses()).stream().anyMatch(Inet6Address.class::isInstance)) {
                return true;
            }
        }
        return false;
    }

    private static String networkAddress() throws Exception {
        for (NetworkInterface networkInterface : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!networkInterface.isUp() || networkInterface.isLoopback() || networkInterface.isPointToPoint()) {
                continue;
            }
            for (InetAddress address : Collections.list(networkInterface.getInetAddresses())) {
                if (address instanceof Inet4Address && address.isSiteLocalAddress()) {
                    return address.getHostAddress();
                }
            }
        }
        return null;
    }

    private static HttpResponse<String> get(String host, String path, String origin) throws Exception {
        return get(host, port, path, origin);
    }

    private static HttpResponse<String> get(String host, int port, String path, String origin) throws Exception {
        return send(HttpRequest.newBuilder(URI.create("http://" + host + ":" + port + path)).GET(), origin);
    }

    private static HttpResponse<String> getAsUser(String host, int port, String path, String origin) throws Exception {
        return send(HttpRequest.newBuilder(URI.create("http://" + host + ":" + port + path)).GET()
                .header("Authorization", CREDENTIALS), origin);
    }

    private static HttpResponse<String> getPageAsUser(String path) throws Exception {
        return send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET()
                .header("Authorization", CREDENTIALS)
                .header("Accept", "text/html"), null);
    }

    private static HttpResponse<String> send(HttpRequest.Builder request, String origin) throws Exception {
        if (origin != null) {
            request.header("Origin", origin);
        }
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    /**
     * An application that allows pages of any origin to read its responses and send it any header,
     * with a CORS filter placed before every other filter.
     */
    @Configuration(proxyBeanMethods = false)
    static class OpenCorsConfiguration {

        @Bean
        FilterRegistrationBean<CorsFilter> corsFilter() {
            CorsConfiguration configuration = new CorsConfiguration();
            configuration.addAllowedOriginPattern("*");
            configuration.addAllowedHeader("*");
            configuration.addAllowedMethod("*");
            UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
            source.registerCorsConfiguration("/**", configuration);
            FilterRegistrationBean<CorsFilter> registration = new FilterRegistrationBean<>(new CorsFilter(source));
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
            return registration;
        }

    }

    /**
     * An application that rejects every request: Spring Security denies them all, and so does
     * a filter placed where a filter resolving the current tenant would be.
     */
    @Configuration(proxyBeanMethods = false)
    static class RejectingConfiguration {

        @Bean
        SecurityFilterChain denyAll(HttpSecurity http) {
            return http.authorizeHttpRequests(requests -> requests.anyRequest().denyAll()).build();
        }

        @Bean
        FilterRegistrationBean<Filter> rejectingFilter() {
            Filter filter = (request, response, chain) -> ((HttpServletResponse) response).setStatus(403);
            FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(filter);
            registration.setOrder(Ordered.LOWEST_PRECEDENCE);
            return registration;
        }

    }

    /**
     * A page from a library used without one of its optional dependencies.
     */
    @Configuration(proxyBeanMethods = false)
    static class BrokenPageConfiguration {

        @Bean
        CardsPage brokenPage() {
            return CardsPage.builder().id("broken").title("Broken").cards(() -> {
                throw new NoClassDefFoundError("com/example/Missing");
            }).build();
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class ObservationConfiguration {

        @Bean
        RecordingObservationHandler recordingObservationHandler() {
            return new RecordingObservationHandler();
        }

    }

    /**
     * Records the path of each request that the application observes.
     */
    static class RecordingObservationHandler implements ObservationHandler<ServerRequestObservationContext> {

        final List<String> requests = new CopyOnWriteArrayList<>();

        @Override
        public void onStart(ServerRequestObservationContext context) {
            this.requests.add(context.getCarrier().getRequestURI());
        }

        @Override
        public boolean supportsContext(Observation.Context context) {
            return context instanceof ServerRequestObservationContext;
        }

    }

    @RestController
    static class FailingController {

        @GetMapping("/fail")
        String fail() {
            throw new IllegalStateException("The catalog is closed");
        }

    }

    /**
     * Both Tomcat and Jetty are on the test class path. The tests run on Tomcat unless they choose
     * Jetty.
     */
    @SpringBootApplication(excludeName = JETTY_AUTO_CONFIGURATION)
    @Import(FailingController.class)
    static class TestApplication {

        @Bean
        CardsPage greetingsPage() {
            return CardsPage.builder()
                    .id("greetings")
                    .title("Greetings")
                    .cards(() -> List.of(Card.builder()
                            .id("hello")
                            .title("Hello")
                            .items(List.of(
                                    InfoItem.of("Language", "English"),
                                    LogItem.of("Logs", lines -> lines.accept("Hello, world")),
                                    LogItem.of("Endless", lines -> {
                                        lines.accept("still running");
                                        new CountDownLatch(1).await();
                                    })))
                            .build()))
                    .build();
        }

    }

    /**
     * An application that runs on Jetty and defines nothing else.
     */
    @EnableAutoConfiguration(excludeName = TOMCAT_AUTO_CONFIGURATION)
    static class JettyApplication {

    }

}
