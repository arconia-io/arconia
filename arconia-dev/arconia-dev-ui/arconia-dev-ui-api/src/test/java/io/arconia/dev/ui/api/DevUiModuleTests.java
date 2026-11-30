package io.arconia.dev.ui.api;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Unit tests for {@link DevUiModule}.
 */
class DevUiModuleTests {

    @Test
    void librariesAndActionsAreKeptInTheOrderTheyWereAdded() {
        Runnable clearAll = () -> {};
        Runnable reset = () -> {};

        DevUiModule module = validModule()
                .library("Spring Framework", String.class)
                .library("Caffeine", List.class)
                .action("clear-all", clearAll)
                .action("reset", reset)
                .build();

        assertThat(module.getLibraries()).containsExactly(new DevUiModule.Library("Spring Framework", String.class),
                new DevUiModule.Library("Caffeine", List.class));
        assertThat(module.getActions()).containsExactly(Map.entry("clear-all", clearAll), Map.entry("reset", reset));
    }

    @Test
    void moduleHasNoContentByDefault() {
        DevUiModule module = validModule().build();

        assertThat(module.getDescription()).isNull();
        assertThat(module.getIcon()).isEqualTo("package");
        assertThat(module.getOrder()).isZero();
        assertThat(module.getDocumentation()).isNull();
        assertThat(module.getPropertiesPrefix()).isNull();
        assertThat(module.getLibraries()).isEmpty();
        assertThat(module.getStatus().get()).isNull();
        assertThat(module.getItems().get()).isEmpty();
        assertThat(module.getPages()).isEmpty();
        assertThat(module.getActions()).isEmpty();
    }

    @Test
    void blankOptionalTextsAreLeftOut() {
        DevUiModule module = validModule().description(" ").documentation("").propertiesPrefix(" ").build();

        assertThat(module.getDescription()).isNull();
        assertThat(module.getDocumentation()).isNull();
        assertThat(module.getPropertiesPrefix()).isNull();
    }

    @Nested
    class Pages {

        @Test
        void pagesAreKeptInTheOrderTheyWereAdded() {
            DevUiModule module = validModule().page(page("sql-migrations")).page(page("java-migrations"), () -> 2).build();

            assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("sql-migrations", "java-migrations");
            assertThat(module.getPages().getFirst().count()).isNull();
        }

        @Test
        void whenTwoPagesHaveTheSameIdThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> validModule().page(page("caches")).page(page("caches")).build())
                    .withMessage("pages of the module 'cache' cannot contain several pages with the id 'caches'");
        }

        @Test
        void whenAPageHasASectionThenThrow() {
            TablePage page = TablePage.builder().id("caches").title("Caches").columns("Cache").rows(List::of)
                    .section(DevUiSection.CONFIGURATION).build();

            assertThatIllegalArgumentException()
                    .isThrownBy(() -> validModule().page(page))
                    .withMessage("page 'caches' cannot have a section: a page of a module is not listed in the navigation");
        }

        @Test
        void whenAPageOrItsCountIsNullThenThrow() {
            assertThatIllegalArgumentException().isThrownBy(() -> validModule().page(null)).withMessage("page cannot be null");
            assertThatIllegalArgumentException().isThrownBy(() -> validModule().page(page("caches"), null))
                    .withMessage("count cannot be null");
        }

    }

    @Nested
    class Actions {

        @Test
        void whenTheNameOfAnActionIsInvalidThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> validModule().action("Clear All", () -> {}))
                    .withMessage("action name 'Clear All' can only contain lowercase letters, digits, and single hyphens between them");
        }

        @Test
        void whenAnActionIsNullThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> validModule().action("clear-all", null))
                    .withMessage("action 'clear-all' cannot be null");
        }

        @Test
        void whenTwoActionsHaveTheSameNameThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> validModule().action("clear-all", () -> {}).action("clear-all", () -> {}))
                    .withMessage("action 'clear-all' is already declared");
        }

    }

    @Test
    void whenAComponentIsInvalidThenThrow() {
        assertThatIllegalArgumentException().isThrownBy(() -> validModule().id(null).build())
                .withMessage("id cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> validModule().id("Spring Cache").build())
                .withMessage("id 'Spring Cache' can only contain lowercase letters, digits, and single hyphens between them");
        assertThatIllegalArgumentException().isThrownBy(() -> validModule().title(" ").build())
                .withMessage("title of the module 'cache' cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> validModule().icon("").build())
                .withMessage("icon cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> validModule().documentation("docs.spring.io").build())
                .withMessage("documentation 'docs.spring.io' of the module 'cache' must be an HTTP or HTTPS URL");
        assertThatIllegalArgumentException().isThrownBy(() -> validModule().items(null).build())
                .withMessage("items cannot be null");
        assertThatIllegalArgumentException().isThrownBy(() -> validModule().library("", String.class))
                .withMessage("name cannot be null or empty");
        assertThatIllegalArgumentException().isThrownBy(() -> validModule().library("Caffeine", null))
                .withMessage("type of the library 'Caffeine' cannot be null");
    }

    private static DevUiModule.Builder validModule() {
        return DevUiModule.builder().id("cache").title("Cache");
    }

    private static TablePage page(String id) {
        return TablePage.builder().id(id).title(id).columns("Name").rows(List::of).build();
    }

}
