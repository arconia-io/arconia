package io.arconia.dev.ui.server.web;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import org.springframework.boot.SpringBootVersion;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.util.HtmlUtils;

import io.arconia.dev.ui.server.logging.ApplicationLogs;

/**
 * The HTML page that loads the Dev UI in the browser.
 */
final class DevUiShell {

    private DevUiShell() {}

    /**
     * Renders the page for a Dev UI served at the given path, which includes the context path.
     */
    static byte[] render(String basePath, DevUiImportMap importMap, DevUiIcons icons, DevUiApplication application) {
        String arconiaVersion = DevUiHelp.arconiaVersion();
        return loadTemplate()
                .replace("{{applicationName}}", HtmlUtils.htmlEscape(application.name()))
                .replace("{{applicationVersion}}", HtmlUtils.htmlEscape(Objects.requireNonNullElse(application.version(), "")))
                .replace("{{applicationStartedAt}}", String.valueOf(application.startedAt()))
                .replace("{{applicationLogs}}", String.valueOf(ApplicationLogs.get().isCapturing()))
                .replace("{{applicationRestart}}", String.valueOf(application.canRestart()))
                .replace("{{springBootVersion}}", HtmlUtils.htmlEscape(SpringBootVersion.getVersion()))
                .replace("{{arconiaVersion}}", HtmlUtils.htmlEscape(Objects.requireNonNullElse(arconiaVersion, "")))
                .replace("{{documentation}}", HtmlUtils.htmlEscape(DevUiHelp.DOCUMENTATION))
                .replace("{{bugReport}}", HtmlUtils.htmlEscape(DevUiHelp.bugReport(arconiaVersion, Runtime.version().toString())))
                .replace("{{featureRequest}}", HtmlUtils.htmlEscape(DevUiHelp.featureRequest()))
                .replace("{{basePath}}", HtmlUtils.htmlEscape(basePath))
                .replace("{{iconsPath}}", HtmlUtils.htmlEscape(icons.path(basePath)))
                .replace("{{staticPath}}", HtmlUtils.htmlEscape(basePath + DevUiStaticResources.PATH))
                .replace("{{themeStylesheet}}", HtmlUtils.htmlEscape(importMap.themeStylesheet(basePath)))
                .replace("{{importMap}}", importMap.toJson(basePath))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static String loadTemplate() {
        try (InputStream inputStream = new ClassPathResource("shell.html", DevUiShell.class).getInputStream()) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException("Cannot load the Dev UI shell", ex);
        }
    }

}
