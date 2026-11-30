package io.arconia.dev.ui.api;

import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * The status of the subject of a {@link Card}, as a word or two with a level, such as "Running"
 * for a container that works as expected.
 * <p>
 * Create a status with the method named after its level, such as {@link #success(String)}.
 *
 * @param text the status in a word or two (e.g. {@code Running})
 * @param level the meaning of the status, which decides how it is shown
 */
@Incubating
public record Status(String text, StatusLevel level) {

    public Status {
        Assert.hasText(text, "text cannot be null or empty");
        Assert.notNull(level, "level cannot be null");
    }

    /**
     * Creates a status for when everything is as expected (e.g. {@code Running}).
     */
    public static Status success(String text) {
        return new Status(text, StatusLevel.SUCCESS);
    }

    /**
     * Creates a status for when something deserves attention but nothing is broken (e.g. {@code
     * 3 pending}).
     */
    public static Status warning(String text) {
        return new Status(text, StatusLevel.WARNING);
    }

    /**
     * Creates a status for when something is broken (e.g. {@code Failed}).
     */
    public static Status error(String text) {
        return new Status(text, StatusLevel.ERROR);
    }

    /**
     * Creates a status that is neither good nor bad, or is unknown (e.g. {@code Unknown}).
     */
    public static Status neutral(String text) {
        return new Status(text, StatusLevel.NEUTRAL);
    }

}
