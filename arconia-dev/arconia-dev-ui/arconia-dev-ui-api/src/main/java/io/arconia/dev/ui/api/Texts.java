package io.arconia.dev.ui.api;

import org.jspecify.annotations.Nullable;

/**
 * Handles optional texts. They usually come from the running application, where a missing text
 * is often an empty string, so a blank text counts as missing.
 */
final class Texts {

    private Texts() {}

    /**
     * Returns the text, or {@code null} when it is missing or blank.
     */
    static @Nullable String orNull(@Nullable String text) {
        return (text != null && !text.isBlank()) ? text : null;
    }

}
