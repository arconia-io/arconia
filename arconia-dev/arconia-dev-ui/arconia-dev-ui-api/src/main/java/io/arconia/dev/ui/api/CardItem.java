package io.arconia.dev.ui.api;

import io.arconia.core.annotations.Incubating;

/**
 * An item of a {@link Card}.
 */
@Incubating
public sealed interface CardItem permits ActionItem, InfoItem, LinkItem, LogItem, MappingItem {

    /**
     * The label of the item.
     */
    String getLabel();

}
