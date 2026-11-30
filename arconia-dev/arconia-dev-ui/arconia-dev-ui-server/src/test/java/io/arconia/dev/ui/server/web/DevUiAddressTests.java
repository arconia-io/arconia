package io.arconia.dev.ui.server.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiAddress}.
 */
class DevUiAddressTests {

    @Test
    void pathOfAPageAsksForIt() {
        assertThat(DevUiAddress.of("/api/pages/loggers")).isEqualTo(new DevUiAddress.Page(null, "loggers"));
        assertThat(DevUiAddress.of("/api/modules/cache/pages/caches")).isEqualTo(new DevUiAddress.Page("cache", "caches"));
    }

    @Test
    void pathOfALogAsksForTheLogOfItsPage() {
        assertThat(DevUiAddress.of("/api/pages/dev-services/logs")).isEqualTo(new DevUiAddress.Log(null, "dev-services"));
        assertThat(DevUiAddress.of("/api/modules/cache/pages/caches/logs")).isEqualTo(new DevUiAddress.Log("cache", "caches"));
    }

    @Test
    void pathOfAnActionAsksForItOnItsPageOrItsModule() {
        assertThat(DevUiAddress.of("/api/pages/loggers/actions/level")).isEqualTo(new DevUiAddress.PageAction(null, "loggers", "level"));
        assertThat(DevUiAddress.of("/api/modules/cache/pages/caches/actions/clear"))
                .isEqualTo(new DevUiAddress.PageAction("cache", "caches", "clear"));
        assertThat(DevUiAddress.of("/api/modules/cache/actions/clear-all")).isEqualTo(new DevUiAddress.ModuleAction("cache", "clear-all"));
    }

    @Test
    void pathsOfTheDevUiItself() {
        assertThat(DevUiAddress.of("/api/pages")).isEqualTo(new DevUiAddress.Navigation());
        assertThat(DevUiAddress.of("/api/logs")).isEqualTo(new DevUiAddress.ApplicationLog());
        assertThat(DevUiAddress.of("/api/actions/restart")).isEqualTo(new DevUiAddress.ApplicationAction("restart"));
    }

    @Test
    void actionOfTheDevUiIsNamedByTheRestOfThePath() {
        assertThat(DevUiAddress.of("/api/actions/")).isEqualTo(new DevUiAddress.ApplicationAction(""));
        assertThat(DevUiAddress.of("/api/actions/restart/now")).isEqualTo(new DevUiAddress.ApplicationAction("restart/now"));
    }

    @Test
    void identifierCanBeOneOfTheWordsOfThePaths() {
        assertThat(DevUiAddress.of("/api/pages/logs")).isEqualTo(new DevUiAddress.Page(null, "logs"));
        assertThat(DevUiAddress.of("/api/pages/logs/logs")).isEqualTo(new DevUiAddress.Log(null, "logs"));
        assertThat(DevUiAddress.of("/api/pages/actions/actions/pages")).isEqualTo(new DevUiAddress.PageAction(null, "actions", "pages"));
        assertThat(DevUiAddress.of("/api/modules/pages/pages/modules")).isEqualTo(new DevUiAddress.Page("pages", "modules"));
        assertThat(DevUiAddress.of("/api/modules/actions/actions/logs")).isEqualTo(new DevUiAddress.ModuleAction("actions", "logs"));
    }

    @Test
    void pathThatEndsWhereTheNameOfAnActionWouldBeAsksForAnActionWithoutName() {
        assertThat(DevUiAddress.of("/api/pages/loggers/actions/")).isEqualTo(new DevUiAddress.PageAction(null, "loggers", ""));
        assertThat(DevUiAddress.of("/api/modules/cache/actions/")).isEqualTo(new DevUiAddress.ModuleAction("cache", ""));
    }

    @ParameterizedTest
    @ValueSource(strings = { "/api/", "/api/pages/", "/api/pagesx", "/api/logsx", "/api/actions", "/api/unknown/loggers", "/api/pages/loggers/",
            "/api/pages/loggers/unknown", "/api/pages/loggers/logs/more", "/api/pages/loggers/actions", "/api/pages/loggers/actions/level/more",
            "/api/pages//logs", "/api/modules", "/api/modules/cache", "/api/modules//pages/caches", "/api/modules/cache/pages/",
            "/api/modules/cache/unknown/caches", "/pages/loggers", "/static/app/app.js", "" })
    void anyOtherPathAsksForNothing(String path) {
        assertThat(DevUiAddress.of(path)).isNull();
    }

}
