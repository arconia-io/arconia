package io.arconia.dev.ui.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link ActionItem}.
 */
class ActionItemTests {

    @Test
    void itemRefersToAnActionByName() {
        ActionItem item = ActionItem.of("Clear all caches", "clear-all");

        assertThat(item.getLabel()).isEqualTo("Clear all caches");
        assertThat(item.getAction()).isEqualTo("clear-all");
        assertThat(item.getIcon()).isNull();
        assertThat(item.getMessage()).isNull();
        assertThat(item).hasToString(
                "ActionItem[label=Clear all caches, action=clear-all, icon=null, message=null, confirmation=null, confirmationTitle=null]");
    }

    @Test
    void itemCanHaveAnIconAndAMessage() {
        ActionItem item = ActionItem.builder().label("Clear all caches").action("clear-all").icon("eraser")
                .message("All caches were cleared").build();

        assertThat(item.getIcon()).isEqualTo("eraser");
        assertThat(item.getMessage()).isEqualTo("All caches were cleared");
    }

    @Test
    void itemCanAskForAConfirmation() {
        ActionItem item = ActionItem.builder().label("Clean").action("clean").confirmation("This drops all the tables.").build();

        assertThat(item.getConfirmation()).isEqualTo("This drops all the tables.");
        assertThat(ActionItem.of("Clean", "clean").getConfirmation()).isNull();
        assertThat(ActionItem.builder().label("Clean").action("clean").confirmation(" ").build().getConfirmation()).isNull();
        assertThat(item).isNotEqualTo(ActionItem.of("Clean", "clean"))
                .isEqualTo(ActionItem.builder().label("Clean").action("clean").confirmation("This drops all the tables.").build());
    }

    @Test
    void confirmationCanHaveATitleOfItsOwn() {
        ActionItem item = ActionItem.builder().label("Clean").action("clean")
                .confirmation("Clean the database?", "This drops all the tables.").build();

        assertThat(item.getConfirmationTitle()).isEqualTo("Clean the database?");
        assertThat(item.getConfirmation()).isEqualTo("This drops all the tables.");
        assertThat(ActionItem.builder().label("Clean").action("clean").confirmation("This drops all the tables.").build().getConfirmationTitle())
                .isNull();
        assertThat(ActionItem.builder().label("Clean").action("clean").confirmation("Clean the database?", " ").build().getConfirmationTitle())
                .isNull();
        assertThat(item).isNotEqualTo(ActionItem.builder().label("Clean").action("clean").confirmation("This drops all the tables.").build());
    }

    @Test
    void blankIconAndMessageAreLeftOut() {
        ActionItem item = ActionItem.builder().label("Clear all caches").action("clear-all").icon(" ").message("").build();

        assertThat(item.getIcon()).isNull();
        assertThat(item.getMessage()).isNull();
    }

    @Test
    void itemsAreEqualWhenTheyAskForTheSameActionTheSameWay() {
        ActionItem item = ActionItem.builder().label("Clear").action("clear").icon("eraser").message("Cleared").build();

        assertThat(item).isEqualTo(ActionItem.builder().label("Clear").action("clear").icon("eraser").message("Cleared").build())
                .hasSameHashCodeAs(ActionItem.builder().label("Clear").action("clear").icon("eraser").message("Cleared").build());
        assertThat(item).isNotEqualTo(ActionItem.of("Clear", "clear"))
                .isNotEqualTo(ActionItem.builder().label("Clear").action("other").icon("eraser").message("Cleared").build())
                .isNotEqualTo(ActionItem.builder().label("Empty").action("clear").icon("eraser").message("Cleared").build());
    }

    @Test
    void whenAComponentIsInvalidThenThrow() {
        assertThatIllegalArgumentException().isThrownBy(() -> ActionItem.of("", "clear-all"))
                .withMessage("label cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> ActionItem.of("Clear all caches", null))
                .withMessage("action cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> ActionItem.of("Clear all caches", "Clear All"))
                .withMessage("action 'Clear All' can only contain lowercase letters, digits, and single hyphens between them");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> ActionItem.builder().label("Clear all caches").action("clear-all").icon("Eraser Icon").build())
                .withMessage("icon 'Eraser Icon' can only contain lowercase letters, digits, and single hyphens between them");
    }

}
