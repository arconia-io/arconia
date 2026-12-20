package io.arconia.dev.ui.server.pages;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.actuate.endpoint.SanitizableData;
import org.springframework.boot.actuate.endpoint.Sanitizer;
import org.springframework.boot.actuate.endpoint.SanitizingFunction;
import org.springframework.core.env.PropertySource;

/**
 * Decides which property values are sensitive and shouldn't be visible to anyone looking at
 * the screen. The Dev UI hides such a value until the developer chooses to reveal it.
 * <p>
 * The decision is made by the Spring Boot sanitizer, which the Actuator endpoints also use.
 * It applies the sanitizing functions the application defines first, then the Spring Boot
 * rules for values that are likely sensitive: credentials, judged by the name of the
 * property, and the few properties known to carry them. On top of those, the Dev UI hides
 * authorization headers, and the properties that list several headers at once, such as the
 * OpenTelemetry exporter environment variables, since they usually carry credentials too.
 * Spring Boot also has a rule that
 * treats every property named like a URL as sensitive. Here, a URL is only sensitive when it
 * contains credentials. Most URLs don't, and they are what a developer is looking for.
 * <p>
 * A sensitive value is hidden as a whole and the developer can reveal it, so hiding one that
 * turns out to be harmless costs a click. The rules for URLs therefore lean towards hiding.
 */
final class SensitiveProperties {

    /**
     * A URL with a password before its host, as in {@code scheme://user:password@host}. The
     * user name can be missing, as in {@code redis://:password@host}, and the password can
     * contain a slash. What follows a {@code ?}, a {@code #} or a {@code ;} is not looked at,
     * because a parameter can hold an {@code @} of its own, as in {@code ;user=me@example.com}.
     */
    private static final String URL_WITH_PASSWORD = "(?s).*://[^/\\s@?#;]*:[^\\s@?#;]+@.*";

    /**
     * A URL with a parameter that is named like a secret, as in {@code ?password=} or
     * {@code ;trustStorePassword=}. The names are the ones JDBC drivers use.
     */
    private static final String URL_WITH_SECRET_PARAMETER =
            "(?is).*[?&;,(][^=?&;,()\\s]*(?:password|pwd|secret|token|passphrase)[^=?&;,()\\s]*=.*";

    /**
     * An Oracle JDBC URL with a user name and a password before its host, as in
     * {@code jdbc:oracle:thin:user/password@host}.
     */
    private static final String ORACLE_URL_WITH_PASSWORD = "(?is)jdbc:oracle:[^:\\s]+:[^/@\\s]+/[^@\\s]+@.*";

    private final Sanitizer sanitizer;

    SensitiveProperties(Collection<SanitizingFunction> applicationFunctions) {
        List<SanitizingFunction> functions = new ArrayList<>(applicationFunctions);
        functions.add(SanitizingFunction.sanitizeValue().ifLikelyCredential().ifLikelySensitiveProperty().ifVcapServices()
                .ifKeyContains("authorization").ifKeyEndsWith("headers"));
        functions.add(SanitizingFunction.sanitizeValue()
                .ifValueStringMatches(URL_WITH_PASSWORD, URL_WITH_SECRET_PARAMETER, ORACLE_URL_WITH_PASSWORD));
        this.sanitizer = new Sanitizer(functions);
    }

    /**
     * Whether the sanitizer would change the given value of a property, which means the value
     * is sensitive. The value itself is kept, so that the developer can reveal it.
     */
    boolean isSensitive(@Nullable PropertySource<?> propertySource, String name, Object value) {
        Object sanitizedValue = this.sanitizer.sanitize(new SanitizableData(propertySource, name, value), true);
        return !value.equals(sanitizedValue);
    }

}
