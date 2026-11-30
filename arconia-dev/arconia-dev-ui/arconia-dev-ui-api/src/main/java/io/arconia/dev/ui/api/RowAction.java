package io.arconia.dev.ui.api;

import io.arconia.core.annotations.Incubating;

/**
 * An action the developer can run on a row of a {@link TablePage}, such as changing the level
 * of a logger. A page declares its actions by name, and the cells of its rows refer to them.
 * <p>
 * An action runs on the thread of the request that triggers it, and several can run at the same
 * time.
 * <p>
 * The row identifier and the value come from the request. The page that shows the row may have
 * been loaded a while ago, so the row may no longer exist, and the value may not be one the row
 * offers. An action must check both, and throw an {@link IllegalArgumentException} with a
 * message for the developer when it cannot accept them. Any other exception is reported as a
 * failure of the action.
 */
@Incubating
@FunctionalInterface
public interface RowAction {

    /**
     * Runs the action on a row.
     *
     * @param rowId the identifier of the row
     * @param value the value the developer chose, which can be empty
     * @throws IllegalArgumentException if the row or the value cannot be accepted
     */
    void perform(String rowId, String value);

}
