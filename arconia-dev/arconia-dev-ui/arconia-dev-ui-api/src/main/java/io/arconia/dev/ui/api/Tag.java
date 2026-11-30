package io.arconia.dev.ui.api;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * A word or two that make a {@link Card} different from others of its kind, such as "Shared"
 * for a container that other applications use too. Use a tag for something worth noticing, not
 * for something true of most cards. A tag doesn't indicate whether the card has a problem. Use
 * a {@link Status} for that.
 *
 * @param text the tag in a word or two (e.g. {@code Shared})
 * @param description what the tag means, in a sentence, shown when the developer points at the
 *                    tag, if any
 */
@Incubating
public record Tag(String text, @Nullable String description) {

    /**
     * A blank description counts as missing.
     */
    public Tag {
        Assert.hasText(text, "text cannot be null or empty");
        description = Texts.orNull(description);
    }

    /**
     * Creates a tag without a description.
     */
    public static Tag of(String text) {
        return new Tag(text, null);
    }

}
