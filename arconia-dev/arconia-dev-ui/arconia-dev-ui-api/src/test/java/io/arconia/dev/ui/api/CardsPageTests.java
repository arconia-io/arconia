package io.arconia.dev.ui.api;

import java.util.List;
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
 * Unit tests for {@link CardsPage}.
 */
class CardsPageTests {

    @Test
    void pageHasGenericIconOrderZeroAndRegularCardsByDefault() {
        CardsPage page = validPage().build();

        assertThat(page.getIcon()).isEqualTo("layout-grid");
        assertThat(page.getOrder()).isZero();
        assertThat(page.getSection()).isNull();
        assertThat(page.getCardWidth()).isEqualTo(CardWidth.REGULAR);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidPages")
    void whenAComponentIsMissingThenThrow(String component, ThrowingCallable creation) {
        assertThatThrownBy(creation)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(component + " cannot be");
    }

    static Stream<Arguments> invalidPages() {
        return Stream.of(
                Arguments.of("id", (ThrowingCallable) () -> validPage().id("").build()),
                Arguments.of("title", (ThrowingCallable) () -> validPage().title("").build()),
                Arguments.of("icon", (ThrowingCallable) () -> validPage().icon("").build()),
                Arguments.of("cardWidth", (ThrowingCallable) () -> validPage().cardWidth(null).build()),
                Arguments.of("cards", (ThrowingCallable) () -> CardsPage.builder().id("page").title("Page").build()));
    }

    /**
     * The rules for names are tested with {@link Names}.
     */
    @Test
    void idAndIconMustBeNames() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> validPage().id("Dev Services").build())
                .withMessage("id 'Dev Services' can only contain lowercase letters, digits, and single hyphens between them");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> validPage().icon("database.svg").build())
                .withMessage("icon 'database.svg' can only contain lowercase letters, digits, and single hyphens between them");
    }

    private static CardsPage.Builder validPage() {
        return CardsPage.builder()
                .id("dev-services")
                .title("Dev Services")
                .cards(List::of);
    }

}
