package io.arconia.dev.ui.api;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link InfoItem}.
 */
class InfoItemTests {

    @Test
    void factoriesAreShortcutsForTheBuilder() {
        assertThat(InfoItem.of("Image", "postgres")).isEqualTo(InfoItem.builder().label("Image").value("postgres").build());
        assertThat(InfoItem.of("Ports", List.of("5432", "8080")))
                .isEqualTo(InfoItem.builder().label("Ports").values(List.of("5432", "8080")).build());
        assertThat(InfoItem.code("Class", "com.example.Product"))
                .isEqualTo(InfoItem.builder().label("Class").value("com.example.Product").code(true).build());
        assertThat(InfoItem.code("Depends on", List.of("dataSource", "flyway")))
                .isEqualTo(InfoItem.builder().label("Depends on").values(List.of("dataSource", "flyway")).code(true).build());
    }

    @Test
    void itemHasNoIconAndValuesThatAreNotCodeByDefault() {
        InfoItem item = InfoItem.of("Image", "postgres");

        assertThat(item.getIcon()).isNull();
        assertThat(item.isCode()).isFalse();
    }

    @Test
    void itemsAreEqualWhenAllTheirComponentsAre() {
        InfoItem item = InfoItem.builder().label("Ports").values(List.of("5432", "8080")).icon("network").build();

        assertThat(item).isEqualTo(InfoItem.builder().label("Ports").values(List.of("5432", "8080")).icon("network").build())
                .hasSameHashCodeAs(InfoItem.builder().label("Ports").values(List.of("5432", "8080")).icon("network").build());
        assertThat(item).isNotEqualTo(InfoItem.builder().label("Port").values(List.of("5432", "8080")).icon("network").build())
                .isNotEqualTo(InfoItem.builder().label("Ports").values(List.of("8080", "5432")).icon("network").build())
                .isNotEqualTo(InfoItem.builder().label("Ports").values(List.of("5432", "8080")).build())
                .isNotEqualTo(InfoItem.builder().label("Ports").values(List.of("5432", "8080")).icon("network").code(true).build());
    }

    @Test
    void itemCanHaveAnIcon() {
        assertThat(InfoItem.builder().label("Image").value("postgres").icon("container").build().getIcon()).isEqualTo("container");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> InfoItem.builder().label("Image").value("postgres").icon("My Icon").build())
                .withMessage("icon 'My Icon' can only contain lowercase letters, digits, and single hyphens between them");
    }

    @Test
    void whenLabelIsMissingThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> InfoItem.builder().value("postgres").build())
                .withMessage("label cannot be null or empty");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> InfoItem.of("", "postgres"))
                .withMessage("label cannot be null or empty");
    }

    /**
     * A value from the application is often missing. The item then shows that it has none.
     */
    @Test
    void valuesThatAreMissingAreLeftOut() {
        assertThat(InfoItem.builder().label("Image").build().getValues()).isEmpty();
        assertThat(InfoItem.of("Image", (String) null).getValues()).isEmpty();
        assertThat(InfoItem.code("Class", (String) null).getValues()).isEmpty();
        assertThat(InfoItem.of("Image", (List<String>) null).getValues()).isEmpty();
        assertThat(InfoItem.of("Ports", Arrays.asList("5432", null, "8080")).getValues()).containsExactly("5432", "8080");
    }

    @Test
    void valuesAreCopied() {
        List<String> values = new ArrayList<>(List.of("postgres"));
        InfoItem item = InfoItem.of("Image", values);

        values.clear();

        assertThat(item.getValues()).containsExactly("postgres");
    }

}
