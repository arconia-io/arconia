package io.arconia.dev.ui.api;

import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

/**
 * The rule for names used in Dev UI addresses and for icon names: lowercase letters, digits,
 * and single hyphens between them.
 */
final class Names {

    private static final Pattern PATTERN = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*+");

    private Names() {}

    /**
     * Validates a name and returns it. The error message includes the name, so that it shows
     * which page or card of an application is at fault.
     */
    static String validate(@Nullable String name, String what) {
        Assert.hasText(name, what + " cannot be null or empty");
        Assert.isTrue(PATTERN.matcher(name).matches(),
                () -> "%s '%s' can only contain lowercase letters, digits, and single hyphens between them".formatted(what, name));
        return name;
    }

    /**
     * Validates an optional name and returns it, or {@code null} when it is missing or blank.
     */
    static @Nullable String validateOptional(@Nullable String name, String what) {
        String given = Texts.orNull(name);
        return (given != null) ? validate(given, what) : null;
    }

}
