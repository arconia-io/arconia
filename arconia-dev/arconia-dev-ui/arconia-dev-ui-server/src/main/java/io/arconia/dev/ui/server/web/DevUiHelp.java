package io.arconia.dev.ui.server.web;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;

import io.arconia.core.ArconiaVersion;
import io.arconia.core.ArconiaDocumentation;

/**
 * The places where the Dev UI sends the developer for help.
 */
final class DevUiHelp {

    static final String DOCUMENTATION = ArconiaDocumentation.url("dev-ui/");

    private static final String NEW_ISSUE = "https://github.com/arconia-io/arconia/issues/new";

    /**
     * The prefix for the title of an issue, which names the module, as the issue templates of
     * the repository require.
     */
    private static final String TITLE = "[Dev UI] ";

    private DevUiHelp() {}

    /**
     * The version of Arconia the application runs on.
     */
    static @Nullable String arconiaVersion() {
        return ArconiaVersion.getVersion();
    }

    /**
     * The form to report a bug, with the fields the Dev UI can fill in already: the Java
     * version, and the Arconia version when it is known.
     */
    static String bugReport(@Nullable String arconiaVersion, String javaVersion) {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("template", "00-bug-report.yml");
        fields.put("title", TITLE);
        fields.put("java-version", javaVersion);
        if (arconiaVersion != null) {
            fields.put("arconia-version", arconiaVersion);
        }
        return form(fields);
    }

    /**
     * The form to request a feature.
     */
    static String featureRequest() {
        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("template", "90-feature-request.yml");
        fields.put("title", TITLE);
        return form(fields);
    }

    /**
     * The URL of a form with the given fields filled in and URL-encoded.
     */
    private static String form(Map<String, String> fields) {
        return fields.entrySet().stream()
                .map(field -> field.getKey() + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8).replace("+", "%20"))
                .collect(Collectors.joining("&", NEW_ISSUE + "?", ""));
    }

}
