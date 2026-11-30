package io.arconia.dev.ui.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link Tag}.
 */
class TagTests {

    @Test
    void whenAComponentIsInvalidThenThrow() {
        assertThatIllegalArgumentException().isThrownBy(() -> Tag.of(" ")).withMessage("text cannot be null or empty");
    }

    /**
     * A description often comes from the running application, where a missing one
     * is an empty text.
     */
    @Test
    void blankDescriptionIsNoDescription() {
        assertThat(new Tag("Shared", " ")).isEqualTo(Tag.of("Shared"));
    }

}
