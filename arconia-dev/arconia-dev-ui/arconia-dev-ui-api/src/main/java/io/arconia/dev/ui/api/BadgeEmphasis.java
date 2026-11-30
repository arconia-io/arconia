package io.arconia.dev.ui.api;

import io.arconia.core.annotations.Incubating;

/**
 * How much a badge in a table cell stands out, from not at all to the most, in shades of the
 * Dev UI color. It helps to tell the badges of a column apart at a glance, such as the HTTP
 * methods of request mappings, from the methods that only read to the one that deletes. A badge
 * doesn't indicate whether something is wrong. Use a {@link Status} for that.
 */
@Incubating
public enum BadgeEmphasis {

    /**
     * A plain badge.
     */
    NONE,

    LOW,

    MEDIUM,

    HIGH,

    /**
     * The badge that stands out the most.
     */
    HIGHEST

}
