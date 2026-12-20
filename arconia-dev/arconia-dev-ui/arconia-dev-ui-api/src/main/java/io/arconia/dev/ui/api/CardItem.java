package io.arconia.dev.ui.api;

/**
 * An item of a {@link Card}.
 */
public sealed interface CardItem permits ActionItem, InfoItem, LinkItem, LogItem, MappingItem {

    /**
     * The label of the item.
     */
    String getLabel();

}
