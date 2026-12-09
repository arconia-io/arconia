package io.arconia.dev.ui.api;

import org.junit.jupiter.api.Test;

import io.arconia.dev.ui.api.MappingItem.Mapping;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link MappingItem}.
 */
class MappingItemTests {

    @Test
    void itemShowsWhatThingsAreMappedTo() {
        MappingItem item = MappingItem.builder().label("Ports").mapping("5432", "54321").mapping("8080", "8080").icon("network")
                .description("The ports of the container, each with the port of this machine it is published to").build();

        assertThat(item.getLabel()).isEqualTo("Ports");
        assertThat(item.getMappings()).containsExactly(new Mapping("5432", "54321"), new Mapping("8080", "8080"));
        assertThat(item.getIcon()).isEqualTo("network");
        assertThat(item.getDescription()).isEqualTo("The ports of the container, each with the port of this machine it is published to");
    }

    @Test
    void itemShowsAllItsMappingsUnlessToldOtherwise() {
        MappingItem item = MappingItem.builder().label("Ports").mapping("5432", "54321").build();

        assertThat(item.getCollapseAfter()).isNull();
        assertThat(MappingItem.builder().label("Ports").mapping("5432", "54321").collapseAfter(6).build().getCollapseAfter()).isEqualTo(6);
    }

    @Test
    void blankIconAndDescriptionAreLeftOut() {
        MappingItem item = MappingItem.builder().label("Ports").mapping("5432", "54321").icon(" ").description("").build();

        assertThat(item.getIcon()).isNull();
        assertThat(item.getDescription()).isNull();
    }

    @Test
    void itemsAreEqualWhenTheyShowTheSameMappingsTheSameWay() {
        MappingItem item = MappingItem.builder().label("Ports").mapping("5432", "54321").build();

        assertThat(item).isEqualTo(MappingItem.builder().label("Ports").mapping("5432", "54321").build())
                .hasSameHashCodeAs(MappingItem.builder().label("Ports").mapping("5432", "54321").build());
        assertThat(item).isNotEqualTo(MappingItem.builder().label("Ports").mapping("5432", "5432").build())
                .isNotEqualTo(MappingItem.builder().label("Other").mapping("5432", "54321").build())
                .isNotEqualTo(MappingItem.builder().label("Ports").mapping("5432", "54321").icon("network").build())
                .isNotEqualTo(MappingItem.builder().label("Ports").mapping("5432", "54321").collapseAfter(6).build());
    }

    @Test
    void whenAComponentIsInvalidThenThrow() {
        assertThatIllegalArgumentException().isThrownBy(() -> MappingItem.builder().mapping("5432", "54321").build())
                .withMessage("label cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> MappingItem.builder().label("Ports").build())
                .withMessage("mappings of the item 'Ports' cannot be empty");
        assertThatIllegalArgumentException().isThrownBy(() -> MappingItem.builder().label("Ports").mapping(" ", "54321"))
                .withMessage("from cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> MappingItem.builder().label("Ports").mapping("5432", null))
                .withMessage("to cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> MappingItem.builder().label("Ports").mapping("5432", "54321").icon("Net Work").build())
                .withMessage("icon 'Net Work' can only contain lowercase letters, digits, and single hyphens between them");
        assertThatIllegalArgumentException().isThrownBy(() -> MappingItem.builder().label("Ports").mapping("5432", "54321").collapseAfter(0).build())
                .withMessage("collapseAfter of the item 'Ports' must be greater than 0");
    }

}
