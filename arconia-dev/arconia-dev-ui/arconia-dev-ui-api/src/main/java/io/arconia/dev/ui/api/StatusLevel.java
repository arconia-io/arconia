package io.arconia.dev.ui.api;

/**
 * The meaning of a {@link Status}, which decides how it is shown.
 */
public enum StatusLevel {

    /**
     * Everything is as expected.
     */
    SUCCESS,

    /**
     * Something deserves attention, but nothing is broken.
     */
    WARNING,

    /**
     * Something is broken.
     */
    ERROR,

    /**
     * The status is neither good nor bad, or is unknown.
     */
    NEUTRAL

}
