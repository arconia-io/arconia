package io.arconia.dev.ui.api;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link TableCell}.
 */
class TableCellTests {

    /**
     * A value from the application is often missing. The cell created for it is empty,
     * but the cell itself always has a text.
     */
    @Test
    void textThatIsNotThereMakesAnEmptyCell() {
        assertThat(TableCell.text("").text()).isEmpty();
        assertThat(TableCell.text(null)).isEqualTo(TableCell.text(""));
        assertThat(TableCell.code(null)).isEqualTo(TableCell.code(""));
        assertThatIllegalArgumentException().isThrownBy(() -> new TableCell.Text(null)).withMessage("text cannot be null");
        assertThatIllegalArgumentException().isThrownBy(() -> new TableCell.Code(null)).withMessage("text cannot be null");
        assertThat(TableCell.secret(null)).isEqualTo(TableCell.text(""));
        assertThatIllegalArgumentException().isThrownBy(() -> new TableCell.Secret(null)).withMessage("text cannot be null");
    }

    @Test
    void secretCellKeepsItsTextOutOfItsDescription() {
        TableCell cell = TableCell.secret("s3cret");

        assertThat(cell).isEqualTo(new TableCell.Secret("s3cret"));
        assertThat(cell.text()).isEqualTo("s3cret");
        assertThat(cell.toString()).doesNotContain("s3cret");
    }

    @Test
    void cellShowsTheSelectedOptionOfAChoice() {
        assertThat(TableCell.choice("level", "INFO", List.of("DEBUG", "INFO")).text()).isEqualTo("INFO");
    }

    @Test
    void optionsOfAChoiceAreCopied() {
        List<String> options = new ArrayList<>(List.of("DEBUG", "INFO"));

        TableCell.Choice cell = new TableCell.Choice("level", "INFO", options);
        options.add("TRACE");

        assertThat(cell.options()).containsExactly("DEBUG", "INFO");
    }

    @Test
    void whenAChoiceIsInvalidThenThrow() {
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.choice("Set Level", "INFO", List.of("INFO")))
                .withMessage("action 'Set Level' can only contain lowercase letters, digits, and single hyphens between them");
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.choice("level", "INFO", List.of()))
                .withMessage("options cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.choice("level", "INFO", null))
                .withMessage("options cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.choice("level", "INFO", Arrays.asList("INFO", " ")))
                .withMessage("options cannot contain null or empty elements");
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.choice("level", "INFO", List.of("INFO", "INFO")))
                .withMessage("options cannot contain the same text twice");
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.choice("level", "WARN", List.of("DEBUG", "INFO")))
                .withMessage("selected 'WARN' is not one of the options");
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.choice("level", null, List.of("DEBUG", "INFO")))
                .withMessage("selected 'null' is not one of the options");
    }

    @Test
    void cellShowsAButtonForAnAction() {
        assertThat(TableCell.button("clear", "Clear").text()).isEqualTo("Clear");
    }

    @Test
    void whenAButtonIsInvalidThenThrow() {
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.button("Clear It", "Clear"))
                .withMessage("action 'Clear It' can only contain lowercase letters, digits, and single hyphens between them");
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.button("clear", " ")).withMessage("label cannot be null or empty");
    }

    @Test
    void cellShowsAStatus() {
        assertThat(TableCell.status(Status.success("Up")).text()).isEqualTo("Up");
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.status(null)).withMessage("status cannot be null");
    }

    @Test
    void badgeDoesNotStandOutUnlessTold() {
        assertThat(TableCell.badge("Any")).isEqualTo(new TableCell.Badge("Any", BadgeEmphasis.NONE));
    }

    @Test
    void whenABadgeIsInvalidThenThrow() {
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.badge(" ")).withMessage("text cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.badge("GET", null)).withMessage("emphasis cannot be null");
    }

    /**
     * A link in a cell follows the same rules as a link on a card, which are tested with
     * {@link Urls}.
     */
    @Test
    void whenALinkIsInvalidThenThrow() {
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.link("Console", "javascript:alert(1)"));
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.link("Console", "//example.com"));
        assertThatIllegalArgumentException().isThrownBy(() -> TableCell.link(" ", "/console"))
                .withMessage("text cannot be null or empty");
    }

}
