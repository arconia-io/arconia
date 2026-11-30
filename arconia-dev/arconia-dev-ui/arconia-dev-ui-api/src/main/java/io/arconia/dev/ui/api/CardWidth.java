package io.arconia.dev.ui.api;

import io.arconia.core.annotations.Incubating;

/**
 * The minimum width of each card on a {@link CardsPage}. Cards are laid out in as many columns
 * as fit on the page, so wider cards mean fewer columns. The height of a card follows its
 * content.
 */
@Incubating
public enum CardWidth {

    /**
     * The width that suits most cards.
     */
    REGULAR,

    /**
     * A wider card, for cards with a lot of content.
     */
    WIDE

}
