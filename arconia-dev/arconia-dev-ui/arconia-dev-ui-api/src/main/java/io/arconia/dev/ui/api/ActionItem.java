package io.arconia.dev.ui.api;

import java.util.Objects;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * An item of a card that the developer clicks to run an action, such as clearing the caches of
 * the application. Only the card of a {@link DevUiModule} can have one. It refers by name to an
 * action declared by that module.
 */
@Incubating
public final class ActionItem implements CardItem {

    private final String label;

    private final String action;

    @Nullable
    private final String icon;

    @Nullable
    private final String message;

    @Nullable
    private final String confirmation;

    @Nullable
    private final String confirmationTitle;

    private ActionItem(Builder builder) {
        Assert.hasText(builder.label, "label cannot be null or empty");
        this.label = builder.label;
        this.action = Names.validate(builder.action, "action");
        this.icon = Names.validateOptional(builder.icon, "icon");
        this.message = Texts.orNull(builder.message);
        this.confirmation = Texts.orNull(builder.confirmation);
        this.confirmationTitle = (this.confirmation != null) ? Texts.orNull(builder.confirmationTitle) : null;
    }

    /**
     * Creates an item for an action.
     *
     * @param label the label of the button (e.g. {@code Clear all caches})
     * @param action the name of an action declared by the module
     */
    public static ActionItem of(String label, String action) {
        return builder().label(label).action(action).build();
    }

    /**
     * The label of the button (e.g. {@code Clear all caches}).
     */
    @Override
    public String getLabel() {
        return label;
    }

    /**
     * The name of the action the button runs.
     */
    public String getAction() {
        return action;
    }

    /**
     * The name of the icon shown with the label, if any.
     */
    @Nullable
    public String getIcon() {
        return icon;
    }

    /**
     * The message shown to the developer once the action is done, if any.
     */
    @Nullable
    public String getMessage() {
        return message;
    }

    /**
     * The confirmation message shown to the developer before the action runs, for an action
     * that cannot be undone, if any. The developer must confirm before the action runs.
     */
    @Nullable
    public String getConfirmation() {
        return confirmation;
    }

    /**
     * The title of the confirmation dialog, if the item has its own.
     */
    @Nullable
    public String getConfirmationTitle() {
        return confirmationTitle;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof ActionItem item && this.label.equals(item.label) && this.action.equals(item.action)
                && Objects.equals(this.icon, item.icon) && Objects.equals(this.message, item.message)
                && Objects.equals(this.confirmation, item.confirmation) && Objects.equals(this.confirmationTitle, item.confirmationTitle);
    }

    @Override
    public int hashCode() {
        return Objects.hash(label, action, icon, message, confirmation, confirmationTitle);
    }

    @Override
    public String toString() {
        return "ActionItem[label=%s, action=%s, icon=%s, message=%s, confirmation=%s, confirmationTitle=%s]"
                .formatted(label, action, icon, message, confirmation, confirmationTitle);
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Builder for {@link ActionItem}.
     */
    public static final class Builder {

        @Nullable
        private String label;
        @Nullable
        private String action;
        @Nullable
        private String icon;
        @Nullable
        private String message;
        @Nullable
        private String confirmation;
        @Nullable
        private String confirmationTitle;

        private Builder() {}

        /**
         * The label of the button (e.g. {@code Clear all caches}).
         */
        public Builder label(String label) {
            this.label = label;
            return this;
        }

        /**
         * The name of an action declared by the module. It can only contain
         * lowercase letters, digits, and single hyphens between them.
         */
        public Builder action(String action) {
            this.action = action;
            return this;
        }

        /**
         * The name of the icon shown with the label, from the
         * <a href="https://lucide.dev/icons">Lucide</a> icon set, if any.
         */
        public Builder icon(@Nullable String icon) {
            this.icon = icon;
            return this;
        }

        /**
         * The message shown to the developer once the action is done (e.g. {@code All caches
         * were cleared}), if any. Without it, the updated card is the only sign that the action
         * ran.
         */
        public Builder message(@Nullable String message) {
            this.message = message;
            return this;
        }

        /**
         * The confirmation message shown to the developer before the action runs, for an action
         * that cannot be undone (e.g. {@code This drops all the tables of the database. It
         * cannot be undone.}). The Dev UI shows it in a dialog, with the label of the item on
         * the confirm button and a way to cancel, and only runs the action once the developer
         * confirms. Without it, the action runs as soon as the developer clicks the button.
         */
        public Builder confirmation(@Nullable String confirmation) {
            this.confirmation = confirmation;
            return this;
        }

        /**
         * The confirmation message shown to the developer before the action runs, with its own
         * title, such as a question (e.g. {@code Clean the database?}). Without a title, the
         * dialog uses the label of the item and the title of the card.
         */
        public Builder confirmation(@Nullable String title, @Nullable String confirmation) {
            this.confirmationTitle = title;
            this.confirmation = confirmation;
            return this;
        }

        public ActionItem build() {
            return new ActionItem(this);
        }

    }

}
