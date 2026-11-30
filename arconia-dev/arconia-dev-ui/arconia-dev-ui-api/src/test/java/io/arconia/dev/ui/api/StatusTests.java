package io.arconia.dev.ui.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link Status}.
 */
class StatusTests {

    @Test
    void statusIsCreatedByWhatItMeans() {
        assertThat(Status.success("Running")).isEqualTo(new Status("Running", StatusLevel.SUCCESS));
        assertThat(Status.warning("3 pending")).isEqualTo(new Status("3 pending", StatusLevel.WARNING));
        assertThat(Status.error("Failed")).isEqualTo(new Status("Failed", StatusLevel.ERROR));
        assertThat(Status.neutral("Unknown")).isEqualTo(new Status("Unknown", StatusLevel.NEUTRAL));
    }

    @Test
    void whenTextIsEmptyThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Status(" ", StatusLevel.SUCCESS))
                .withMessage("text cannot be null or empty");
    }

    @Test
    void whenLevelIsNullThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new Status("Running", null))
                .withMessage("level cannot be null");
    }

}
