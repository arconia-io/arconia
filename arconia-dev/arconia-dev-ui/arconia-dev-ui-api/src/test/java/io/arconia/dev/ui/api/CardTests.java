package io.arconia.dev.ui.api;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link Card}.
 */
class CardTests {

    /**
     * Unlike a link on the card, the documentation can't be a path of the application.
     */
    @Test
    void documentationMustBeHttpUrl() {
        assertThat(Card.builder().id("java").title("Java").documentation("https://docs.oracle.com/en/java/").build().getDocumentation())
                .isEqualTo("https://docs.oracle.com/en/java/");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Card.builder().id("java").title("Java").documentation("/docs").build())
                .withMessage("documentation '/docs' of the card 'java' must be an HTTP or HTTPS URL");
    }

    @Test
    void whatIsOptionalAndBlankIsLeftOut() {
        Card card = Card.builder().id("data").title("Data").description(" ").icon("").documentation("").propertiesPrefix(" ").build();

        assertThat(card.getDescription()).isNull();
        assertThat(card.getIcon()).isNull();
        assertThat(card.getDocumentation()).isNull();
        assertThat(card.getPropertiesPrefix()).isNull();
    }

    @Test
    void itemsCanBeGivenOneByOneOrAsListOfOneKindAndKeepTheirOrder() {
        InfoItem image = InfoItem.of("Image", "postgres");
        LinkItem console = LinkItem.of("Console", "/console");

        assertThat(Card.builder().id("data").title("Data").items(List.of(image)).build().getItems()).containsExactly(image);
        assertThat(Card.builder().id("data").title("Data").items(image, console).build().getItems()).containsExactly(image, console);
    }

    @Test
    void cardCanHaveAnIcon() {
        assertThat(Card.builder().id("java").title("Java").icon("coffee").build().getIcon()).isEqualTo("coffee");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Card.builder().id("java").title("Java").icon("My Icon").build())
                .withMessage("icon 'My Icon' can only contain lowercase letters, digits, and single hyphens between them");
    }

    @Test
    void cardHasNothingButItsIdAndTitleByDefault() {
        Card card = Card.builder().id("postgresql").title("PostgreSQL").build();

        assertThat(card.getDescription()).isNull();
        assertThat(card.getIcon()).isNull();
        assertThat(card.getDocumentation()).isNull();
        assertThat(card.getPropertiesPrefix()).isNull();
        assertThat(card.getStatus()).isNull();
        assertThat(card.getTags()).isEmpty();
        assertThat(card.getItems()).isEmpty();
    }

    @Test
    void itemsAndTagsAreCopied() {
        List<CardItem> items = new ArrayList<>(List.of(InfoItem.of("Image", "postgres")));
        List<Tag> tags = new ArrayList<>(List.of(Tag.of("Shared")));
        Card card = Card.builder().id("postgresql").title("PostgreSQL").items(items).tags(tags).build();

        items.clear();
        tags.clear();

        assertThat(card.getItems()).hasSize(1);
        assertThat(card.getTags()).hasSize(1);
    }

    @Test
    void whenSeveralLogsHaveTheSameLabelThenThrow() {
        LogSource source = lines -> {};

        assertThatIllegalArgumentException()
                .isThrownBy(() -> Card.builder().id("postgresql").title("PostgreSQL")
                        .items(List.of(LogItem.of("Logs", source), InfoItem.of("Image", "postgres"), LogItem.of("Logs", source)))
                        .build())
                .withMessage("items of the card 'postgresql' cannot contain several logs with the label 'Logs'");
    }

    @Test
    void itemsOfDifferentKindsCanHaveTheSameLabel() {
        Card card = Card.builder().id("postgresql").title("PostgreSQL")
                .items(List.of(InfoItem.of("Logs", "Available"), LogItem.of("Logs", lines -> {}), LogItem.of("Audit logs", lines -> {})))
                .build();

        assertThat(card.getItems()).hasSize(3);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCards")
    void whenAComponentIsInvalidThenThrow(String component, ThrowingCallable creation) {
        assertThatThrownBy(creation)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(component)
                .hasMessageContaining(" cannot");
    }

    @Test
    void messageOfAnInvalidCardSaysWhichCardItIs() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Card.builder().id("HikariCP").title(" ").build())
                .withMessage("title of the card 'HikariCP' cannot be null or empty");
    }

    @ParameterizedTest
    @ValueSource(strings = { "postgresql", "Orders_DB", "HikariCP", "jakarta.servlet-api", "com.example:shop", "PostgreSQL 18" })
    void idCanBeAnyTextThatTellsTheCardApart(String id) {
        assertThat(Card.builder().id(id).title("Card").build().getId()).isEqualTo(id);
    }

    static Stream<Arguments> invalidCards() {
        return Stream.of(
                Arguments.of("id", (ThrowingCallable) () -> Card.builder().title("Card").build()),
                Arguments.of("items", (ThrowingCallable) () -> Card.builder().id("postgresql").title("Card").items((List<CardItem>) null).build()),
                Arguments.of("items", (ThrowingCallable) () -> Card.builder().id("postgresql").title("Card")
                        .items(Arrays.asList(InfoItem.of("Image", "postgres"), null)).build()));
    }

    @Test
    void cardHasNoTagsUnlessItIsGivenSome() {
        Tag shared = new Tag("Shared", "Other applications can connect to this container.");

        assertThat(Card.builder().id("redis").title("Redis").tags(shared, Tag.of("Discovered")).build().getTags())
                .containsExactly(shared, Tag.of("Discovered"));
    }

    @Test
    void whenTagsAreInvalidThenThrow() {
        assertThatIllegalArgumentException().isThrownBy(() -> Card.builder().id("redis").title("Redis").tags((List<Tag>) null).build())
                .withMessage("tags cannot be null");
        assertThatIllegalArgumentException().isThrownBy(() -> Card.builder().id("redis").title("Redis").tags(Tag.of("Shared"), null).build())
                .withMessage("tags of the card 'redis' cannot contain null elements");
    }

}
