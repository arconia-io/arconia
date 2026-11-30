package io.arconia.dev.ui.server.web;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.json.BasicJsonTester;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.arconia.dev.ui.api.CardsPage;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.TablePage;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiActions}.
 */
@ExtendWith(OutputCaptureExtension.class)
class DevUiActionsTests {

    private static final String LEVEL_PATH = "/api/pages/loggers/actions/level";

    private final BasicJsonTester json = new BasicJsonTester(getClass());

    private final List<String> performed = new ArrayList<>();

    private final DevUiActions actions = new DevUiActions(new DevUiPages(List.of(
            TablePage.builder()
                    .id("loggers")
                    .title("Loggers")
                    .columns("Logger", "Level")
                    .rows(List::of)
                    .action("level", (rowId, value) -> this.performed.add(rowId + "=" + value))
                    .action("picky", (rowId, value) -> {
                        throw new IllegalArgumentException("'%s' is not a level".formatted(value));
                    })
                    .action("speechless", (rowId, value) -> {
                        throw new IllegalArgumentException();
                    })
                    .action("broken", (rowId, value) -> {
                        throw new IllegalStateException("logging system not available");
                    })
                    .build(),
            CardsPage.builder().id("dev-services").title("Dev Services").cards(List::of).build()),
            new DevUiIcons(DevUiImportMap.load())), application(), new DevUiModules(List.of(
                    DevUiModule.builder()
                            .id("cache")
                            .title("Cache")
                            .action("clear-all", () -> this.performed.add("clear-all"))
                            .action("picky", () -> {
                                throw new IllegalArgumentException("There is nothing to clear");
                            })
                            .action("broken", () -> {
                                throw new IllegalStateException("cache manager not available");
                            })
                            .page(TablePage.builder()
                                    .id("caches")
                                    .title("Caches")
                                    .columns("Cache", "Action")
                                    .rows(List::of)
                                    .action("clear", (rowId, value) -> this.performed.add("clear " + rowId + "=" + value))
                                    .build())
                            .build()),
                    new DevUiIcons(DevUiImportMap.load())));

    @Nested
    class PageActions {

        @Test
        void actionIsPerformedWithTheTargetAndTheValue() throws Exception {
            MockHttpServletResponse response = perform(LEVEL_PATH, """
                    { "target": "io.arconia.Shop$Cart", "value": "DEBUG" }
                    """);

            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
            assertThat(response.getContentAsByteArray()).isEmpty();
            assertThat(performed).containsExactly("io.arconia.Shop$Cart=DEBUG");
        }

        @Test
        void valueCanBeEmpty() throws Exception {
            MockHttpServletResponse response = perform(LEVEL_PATH, """
                    { "target": "ROOT", "value": "" }
                    """);

            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(performed).containsExactly("ROOT=");
        }

        @Test
        void contentTypeCanCarryParameters() throws Exception {
            MockHttpServletRequest request = request("""
                    { "target": "ROOT", "value": "INFO" }
                    """);
            request.setContentType("application/json;charset=UTF-8");

            assertThat(perform(LEVEL_PATH, request).getStatus()).isEqualTo(204);
        }

        @Test
        void unknownPageIsNotFound() throws Exception {
            MockHttpServletResponse response = perform("/api/pages/unknown/actions/level", """
                    { "target": "ROOT", "value": "INFO" }
                    """);

            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                    {
                      "error": {
                        "status": 404,
                        "message": "The page 'unknown' doesn't exist"
                      }
                    }
                    """);
        }

        @ParameterizedTest
        @ValueSource(strings = { "/api/pages/loggers/actions/unknown", "/api/pages/loggers/actions/" })
        void unknownActionIsNotFound(String path) throws Exception {
            MockHttpServletResponse response = perform(path, """
                    { "target": "ROOT", "value": "INFO" }
                    """);

            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString()).contains("The page 'Loggers' has no action '");
            assertThat(performed).isEmpty();
        }

        /**
         * A path that continues after the name of an action is not the path of an action.
         */
        @Test
        void pathThatGoesOnAfterAnActionIsNotFound() throws Exception {
            MockHttpServletResponse response = perform("/api/pages/loggers/actions/level/more", """
                    { "target": "ROOT", "value": "INFO" }
                    """);

            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(performed).isEmpty();
        }

        @Test
        void pageOfCardsHasNoActions() throws Exception {
            MockHttpServletResponse response = perform("/api/pages/dev-services/actions/level", """
                    { "target": "postgresql", "value": "stop" }
                    """);

            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString()).contains("The page 'Dev Services' has no action 'level'");
        }

        @ParameterizedTest
        @ValueSource(strings = { "text/plain", "application/x-www-form-urlencoded", "not a media type" })
        void requestThatIsNotJsonIsNotSupported(String contentType) throws Exception {
            MockHttpServletRequest request = request("""
                    { "target": "ROOT", "value": "INFO" }
                    """);
            request.setContentType(contentType);

            MockHttpServletResponse response = perform(LEVEL_PATH, request);

            assertThat(response.getStatus()).isEqualTo(415);
            assertThat(response.getContentAsString()).contains("An action request must be JSON");
            assertThat(performed).isEmpty();
        }

        @Test
        void requestWithoutContentTypeIsNotSupported() throws Exception {
            MockHttpServletRequest request = request("""
                    { "target": "ROOT", "value": "INFO" }
                    """);
            request.setContentType(null);

            assertThat(perform(LEVEL_PATH, request).getStatus()).isEqualTo(415);
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "",
                "not json",
                "[]",
                "{}",
                """
                { "target": "ROOT" }
                """,
                """
                { "value": "INFO" }
                """,
                """
                { "target": " ", "value": "INFO" }
                """,
                """
                { "target": null, "value": "INFO" }
                """,
                """
                { "target": { "name": "ROOT" }, "value": "INFO" }
                """ })
        void requestWithoutATargetAndAValueIsBad(String content) throws Exception {
            MockHttpServletResponse response = perform(LEVEL_PATH, content);

            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                    {
                      "error": {
                        "status": 400,
                        "message": "An action request must be a JSON object with a 'target' and a 'value'"
                      }
                    }
                    """);
            assertThat(performed).isEmpty();
        }

        @Test
        void requestThatIsTooLargeIsNotRead() throws Exception {
            String content = """
                    { "target": "ROOT", "value": "%s" }
                    """.formatted("x".repeat(DevUiActions.MAX_REQUEST_SIZE));

            MockHttpServletResponse response = perform(LEVEL_PATH, content);

            assertThat(response.getStatus()).isEqualTo(413);
            assertThat(response.getContentAsString()).contains("An action request can be at most 16384 bytes");
            assertThat(performed).isEmpty();
        }

        @Test
        void whatTheActionDoesNotAcceptIsReportedWithItsMessage(CapturedOutput output) throws Exception {
            MockHttpServletResponse response = perform("/api/pages/loggers/actions/picky", """
                    { "target": "ROOT", "value": "LOUD" }
                    """);

            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                    {
                      "error": {
                        "status": 400,
                        "message": "'LOUD' is not a level"
                      }
                    }
                    """);
            assertThat(output).doesNotContain("LOUD");
        }

        @Test
        void whatTheActionDoesNotAcceptWithoutSayingWhyIsReported() throws Exception {
            MockHttpServletResponse response = perform("/api/pages/loggers/actions/speechless", """
                    { "target": "ROOT", "value": "LOUD" }
                    """);

            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(response.getContentAsString()).contains("The page 'Loggers' doesn't accept the value");
        }

        @Test
        void failureOfTheActionIsLoggedAndReported(CapturedOutput output) throws Exception {
            MockHttpServletResponse response = perform("/api/pages/loggers/actions/broken", """
                    { "target": "ROOT", "value": "INFO" }
                    """);

            assertThat(response.getStatus()).isEqualTo(500);
            assertThat(json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                    {
                      "error": {
                        "status": 500,
                        "message": "The action 'broken' of the page 'Loggers' failed: logging system not available"
                      }
                    }
                    """);
            assertThat(output).contains("The action 'broken' of the Dev UI page 'loggers' failed")
                    .contains("java.lang.IllegalStateException: logging system not available");
        }

    }

    @Nested
    class ModuleActions {

        @Test
        void actionOfAModuleIsPerformedWithoutAnythingToRead() throws Exception {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", DevUiServlet.BASE_PATH);

            MockHttpServletResponse response = perform("/api/modules/cache/actions/clear-all", request);

            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
            assertThat(performed).containsExactly("clear-all");
        }

        @Test
        void actionOfAPageOfAModuleIsPerformedWithTheTargetAndTheValue() throws Exception {
            MockHttpServletResponse response = perform("/api/modules/cache/pages/caches/actions/clear", """
                    { "target": "products", "value": "" }
                    """);

            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(performed).containsExactly("clear products=");
        }

        @Test
        void unknownModuleIsNotFound() throws Exception {
            MockHttpServletResponse response = perform("/api/modules/unknown/actions/clear-all", "");

            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString()).contains("The module 'unknown' doesn't exist");
        }

        @ParameterizedTest
        @ValueSource(strings = { "/api/modules/cache/actions/unknown", "/api/modules/cache/actions/", "/api/modules/cache/actions/clear" })
        void unknownActionOfAModuleIsNotFound(String path) throws Exception {
            MockHttpServletResponse response = perform(path, "");

            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString()).contains("The module 'Cache' has no action '");
            assertThat(performed).isEmpty();
        }

        @Test
        void unknownPageOfAModuleIsNotFound() throws Exception {
            MockHttpServletResponse response = perform("/api/modules/cache/pages/unknown/actions/clear", """
                    { "target": "products", "value": "" }
                    """);

            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString()).contains("The module 'Cache' has no page 'unknown'");
        }

        @Test
        void unknownActionOfAPageOfAModuleIsNotFound() throws Exception {
            MockHttpServletResponse response = perform("/api/modules/cache/pages/caches/actions/clear-all", """
                    { "target": "products", "value": "" }
                    """);

            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentAsString()).contains("The page 'Caches' has no action 'clear-all'");
        }

        @Test
        void whatTheActionOfAModuleDoesNotAcceptIsReportedWithItsMessage() throws Exception {
            MockHttpServletResponse response = perform("/api/modules/cache/actions/picky", "");

            assertThat(response.getStatus()).isEqualTo(400);
            assertThat(response.getContentAsString()).contains("There is nothing to clear");
        }

        @Test
        void failureOfTheActionOfAModuleIsLoggedAndReported(CapturedOutput output) throws Exception {
            MockHttpServletResponse response = perform("/api/modules/cache/actions/broken", "");

            assertThat(response.getStatus()).isEqualTo(500);
            assertThat(json.from(response.getContentAsString())).isStrictlyEqualToJson("""
                    {
                      "error": {
                        "status": 500,
                        "message": "The action 'broken' of the module 'Cache' failed: cache manager not available"
                      }
                    }
                    """);
            assertThat(output).contains("The action 'broken' of the Dev UI module 'cache' failed")
                    .contains("java.lang.IllegalStateException: cache manager not available");
        }

    }

    @Nested
    class Restart {

        @Test
        void applicationIsRestartedWhenDevToolsCanRestartIt(CapturedOutput output) throws Exception {
            AtomicInteger restarts = new AtomicInteger();
            DevUiIcons icons = new DevUiIcons(DevUiImportMap.load());
            DevUiActions restartable = new DevUiActions(new DevUiPages(List.of(), icons),
                    new DevUiApplication(new GenericApplicationContext(), () -> true, whenItFails -> restarts.incrementAndGet()),
                    new DevUiModules(List.of(), icons));
            MockHttpServletResponse response = new MockHttpServletResponse();

            restartable.perform("/api/actions/restart", request(""), response);

            assertThat(response.getStatus()).isEqualTo(202);
            assertThat(restarts).hasValue(1);
            assertThat(output).contains("Restarting the application (requested from the Dev UI)");
        }

    }

    @Nested
    class Paths {

        /**
         * How a path is read is up to {@link DevUiAddress}. One path of each kind of action is
         * enough here.
         */
        @ParameterizedTest
        @ValueSource(strings = { "/api/actions/restart", LEVEL_PATH, "/api/modules/cache/actions/clear-all" })
        void pathsOfActionsAreHandled(String path) {
            assertThat(DevUiActions.handles(path)).isTrue();
        }

        @ParameterizedTest
        @ValueSource(strings = { "/api/pages/loggers", "/api/pages/loggers/logs", "/api/modules/cache/pages/caches", "/static/app/app.js" })
        void otherPathsAreNotHandled(String path) {
            assertThat(DevUiActions.handles(path)).isFalse();
        }

        @ParameterizedTest
        @ValueSource(strings = { "/api/actions/unknown", "/api/actions/", "/api/actions/restart/now" })
        void unknownActionOfTheDevUiIsNotFound(String path) throws Exception {
            MockHttpServletResponse response = perform(path, "");

            assertThat(response.getStatus()).isEqualTo(404);
            assertThat(response.getContentType()).isEqualTo("application/json");
        }

    }

    private MockHttpServletResponse perform(String path, String content) throws Exception {
        return perform(path, request(content));
    }

    private MockHttpServletResponse perform(String path, MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        this.actions.perform(path, request, response);
        return response;
    }

    private static MockHttpServletRequest request(String content) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", DevUiServlet.BASE_PATH);
        request.setContentType(MediaType.APPLICATION_JSON_VALUE);
        request.setContent(content.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    private static DevUiApplication application() {
        GenericApplicationContext applicationContext = new GenericApplicationContext();
        applicationContext.refresh();
        return new DevUiApplication(applicationContext);
    }

}
