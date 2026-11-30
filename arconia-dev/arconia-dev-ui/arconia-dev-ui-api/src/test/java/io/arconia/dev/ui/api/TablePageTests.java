package io.arconia.dev.ui.api;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link TablePage}.
 */
class TablePageTests {

    @Test
    void pageHasGenericIconAndOrderZeroByDefault() {
        TablePage page = validPage().build();

        assertThat(page.getIcon()).isEqualTo("table");
        assertThat(page.getOrder()).isZero();
        assertThat(page.getSection()).isNull();
        assertThat(page.getFilterColumn()).isNull();
        assertThat(page.getCopyColumn()).isNull();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidPages")
    void whenAComponentIsInvalidThenThrow(String component, ThrowingCallable creation) {
        assertThatThrownBy(creation)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(component + " cannot");
    }

    /**
     * The rules for names are tested with {@link Names}.
     */
    @Test
    void idMustBeName() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> validPage().id("my environment").build())
                .withMessage("id 'my environment' can only contain lowercase letters, digits, and single hyphens between them");
    }

    @Test
    void columnsCanBeListedOneByOne() {
        assertThat(validPage().columns("Table", "Rows").build().getColumns()).containsExactly("Table", "Rows");
    }

    @Test
    void whenTwoColumnsHaveTheSameTitleThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> validPage().columns(List.of("Name", "Name")).build())
                .withMessage("columns cannot contain the same title twice");
    }

    @Test
    void columnsToFilterByAndToCopyAreAnyOfTheColumns() {
        TablePage page = validPage().filterColumn("Value").copyColumn("Property").build();

        assertThat(page.getFilterColumn()).isEqualTo("Value");
        assertThat(page.getCopyColumn()).isEqualTo("Property");
    }

    @Test
    void whenTheColumnToFilterByIsNotOneOfTheColumnsThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> validPage().filterColumn("Source").build())
                .withMessage("filterColumn 'Source' is not one of the columns");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> validPage().copyColumn("Source").build())
                .withMessage("copyColumn 'Source' is not one of the columns");
    }

    @Test
    void whenActionsAreDeclaredThenTheyAreKeptByNameInOrder() {
        RowAction level = (rowId, value) -> {};
        RowAction reset = (rowId, value) -> {};

        TablePage page = validPage().action("level", level).action("reset", reset).build();

        assertThat(page.getActions()).containsExactly(Map.entry("level", level), Map.entry("reset", reset));
        assertThat(validPage().build().getActions()).isEmpty();
    }

    @Test
    void whenTheNameOfAnActionIsInvalidThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> validPage().action("Set Level", (rowId, value) -> {}))
                .withMessage("action name 'Set Level' can only contain lowercase letters, digits, and single hyphens between them");
    }

    @Test
    void whenAnActionIsNullThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> validPage().action("level", null))
                .withMessage("action 'level' cannot be null");
    }

    @Test
    void whenTwoActionsHaveTheSameNameThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> validPage().action("level", (rowId, value) -> {}).action("level", (rowId, value) -> {}))
                .withMessage("action 'level' is already declared");
    }

    static Stream<Arguments> invalidPages() {
        return Stream.of(
                Arguments.of("id", (ThrowingCallable) () -> validPage().id(null).build()),
                Arguments.of("title", (ThrowingCallable) () -> validPage().title("").build()),
                Arguments.of("icon", (ThrowingCallable) () -> validPage().icon("").build()),
                Arguments.of("columns", (ThrowingCallable) () -> validPage().columns(List.of()).build()),
                Arguments.of("columns", (ThrowingCallable) () -> validPage().columns(Arrays.asList("Property", " ")).build()),
                Arguments.of("rows", (ThrowingCallable) () -> validPage().rows(null).build()));
    }

    private static TablePage.Builder validPage() {
        return TablePage.builder().id("environment").title("Environment").columns(List.of("Property", "Value")).rows(List::of);
    }

}
