package io.arconia.openfeature.provider.unleash.autoconfigure.devui;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.autoconfigure.devui.OpenFeatureDevUiAutoConfiguration;
import io.arconia.openfeature.provider.unleash.UnleashStub;
import io.arconia.openfeature.provider.unleash.autoconfigure.UnleashFeatureProviderAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link UnleashFeatureProviderDevUiAutoConfiguration}.
 */
class UnleashFeatureProviderDevUiAutoConfigurationTests {

    private final UnleashStub unleash = new UnleashStub();

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(UnleashFeatureProviderAutoConfiguration.class, OpenFeatureAutoConfiguration.class,
                    RestClientAutoConfiguration.class, OpenFeatureDevUiAutoConfiguration.class, UnleashFeatureProviderDevUiAutoConfiguration.class))
            .withPropertyValues("arconia.openfeature.unleash.url=" + unleash.getApiUrl(), "arconia.openfeature.unleash.metrics.enabled=false");

    @AfterEach
    void close() {
        unleash.close();
    }

    @Test
    void whenProviderConfiguredThenTheFlagsPageIsAddedToTheOpenFeatureModule() {
        contextRunner.run(context -> {
            DevUiModule module = context.getBean(DevUiModule.class);
            assertThat(module.getId()).isEqualTo("openfeature");
            assertThat(module.getPages()).singleElement().satisfies(page -> {
                assertThat(page.page().getId()).isEqualTo("unleash-flags");
                assertThat(page.page().getTitle()).isEqualTo("Flags in Unleash");
                assertThat(page.count()).isNotNull();
                assertThat(page.count().get()).isEqualTo(11);
            });
        });
    }

    @Test
    void whenFlagsFetchedThenPageListsThemByName() {
        contextRunner.run(context -> {
            TablePage page = (TablePage) context.getBean(DevUiModule.class).getPages().getFirst().page();
            assertThat(page.getColumns()).containsExactly("Name", "Project", "Type", "State");

            List<TableRow> rows = page.getRows().get();
            assertThat(rows).extracting(TableRow::getId).startsWith("banner", "beta", "book-management");
            TableRow bookManagement = rows.stream().filter(row -> row.getId().equals("book-management")).findFirst().orElseThrow();
            assertThat(bookManagement.getCells()).containsExactly(TableCell.code("book-management"), TableCell.text("library"),
                    TableCell.badge("release"), TableCell.status(Status.success("Enabled")));
            TableRow reporting = rows.stream().filter(row -> row.getId().equals("reporting")).findFirst().orElseThrow();
            assertThat(reporting.getCells().getLast()).isEqualTo(TableCell.status(Status.neutral("Disabled")));
        });
    }

    @Test
    void whenProviderDisabledThenNothingIsContributed() {
        contextRunner.withPropertyValues("arconia.openfeature.unleash.enabled=false")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getPages()).isEmpty());
    }

    @Test
    void whenDevUiMissingThenNothingIsContributed() {
        contextRunner.withClassLoader(new FilteredClassLoader(DevUiModule.class))
                .run(context -> assertThat(context).doesNotHaveBean(UnleashFeatureProviderDevUiAutoConfiguration.class));
    }

}
