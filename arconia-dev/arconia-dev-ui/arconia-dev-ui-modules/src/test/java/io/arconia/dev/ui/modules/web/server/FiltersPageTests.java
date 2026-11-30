package io.arconia.dev.ui.modules.web.server;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link FiltersPage}. What the page lists is tested with a running
 * application, in {@code DevUiModulesIT}.
 */
class FiltersPageTests {

    @ParameterizedTest
    @CsvSource({
            "-2147483648, Highest precedence",
            "-2147483638, Highest precedence + 10",
            "2147483647, Lowest precedence",
            "2147483642, Lowest precedence - 5",
            "-100, -100",
            "0, 0",
            "5, 5" })
    void orderCloseToAnEndIsToldFromThatEnd(int order, String text) {
        assertThat(FiltersPage.order(order)).isEqualTo(text);
    }

}
