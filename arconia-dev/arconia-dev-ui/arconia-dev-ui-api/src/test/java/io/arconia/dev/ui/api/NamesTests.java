package io.arconia.dev.ui.api;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link Names}.
 */
class NamesTests {

    @ParameterizedTest
    @ValueSource(strings = { "postgresql", "dev-services", "h2", "layout-grid", "v2-api" })
    void nameOfLowercaseWordsJoinedByHyphensIsValid(String name) {
        assertThat(Names.validate(name, "id")).isEqualTo(name);
    }

    @ParameterizedTest
    @ValueSource(strings = { "Dev-Services", "dev services", "dev_services", "dev/services", "-dev", "dev-", "dev--services",
            "database.svg", "../database" })
    void whenNameCannotBeUsedInUrlThenThrow(String name) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Names.validate(name, "id"))
                .withMessage("id '%s' can only contain lowercase letters, digits, and single hyphens between them", name);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void whenNameIsMissingThenThrow(String name) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Names.validate(name, "icon"))
                .withMessage("icon cannot be null or empty");
    }

    /**
     * An optional name often comes from the running application, where a missing one
     * is an empty text.
     */
    @Test
    void optionalNameThatIsMissingOrBlankIsNoName() {
        assertThat(Names.validateOptional(null, "icon")).isNull();
        assertThat(Names.validateOptional(" ", "icon")).isNull();
        assertThat(Names.validateOptional("database", "icon")).isEqualTo("database");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Names.validateOptional("My Icon", "icon"))
                .withMessage("icon 'My Icon' can only contain lowercase letters, digits, and single hyphens between them");
    }

}
