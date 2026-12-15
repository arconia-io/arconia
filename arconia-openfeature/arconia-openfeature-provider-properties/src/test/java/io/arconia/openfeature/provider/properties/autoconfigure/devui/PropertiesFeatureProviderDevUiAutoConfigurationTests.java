package io.arconia.openfeature.provider.properties.autoconfigure.devui;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.ModulePage;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.autoconfigure.devui.OpenFeatureDevUiAutoConfiguration;
import io.arconia.openfeature.provider.properties.autoconfigure.PropertiesFeatureProviderAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link PropertiesFeatureProviderDevUiAutoConfiguration}.
 */
class PropertiesFeatureProviderDevUiAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertiesFeatureProviderAutoConfiguration.class, OpenFeatureAutoConfiguration.class,
                    OpenFeatureDevUiAutoConfiguration.class, PropertiesFeatureProviderDevUiAutoConfiguration.class))
            .withPropertyValues(
                    "arconia.openfeature.flags.reporting.when.tenant-id=zeppelin,acme",
                    "arconia.openfeature.flags.reporting.when.application-version.from=2.4.0",
                    "arconia.openfeature.flags.reporting.when.application-version.until=3.0.0",
                    "arconia.openfeature.flags.reporting.when.period.until=2027-03-01T00:00:00Z",
                    "arconia.openfeature.flags.reporting.when.attributes.region=dk",
                    "arconia.openfeature.flags.banner-text.value=Hello",
                    "arconia.openfeature.flags.billing.enabled=false");

    @Test
    void whenFlagsDefinedThenTheFlagsPageIsAddedToTheOpenFeatureModule() {
        contextRunner.run(context -> {
            DevUiModule module = context.getBean(DevUiModule.class);
            assertThat(module.getId()).isEqualTo("openfeature");
            assertThat(module.getPages()).singleElement().satisfies(page -> {
                assertThat(page.page().getId()).isEqualTo("properties-flags");
                assertThat(page.page().getTitle()).isEqualTo("Flags in properties");
                assertThat(page.count()).isNotNull();
                assertThat(page.count().get()).isEqualTo(3);
            });
        });
    }

    @Test
    void whenNoFlagsDefinedThenTheOpenFeatureModuleHasNoFlagsPage() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(PropertiesFeatureProviderAutoConfiguration.class, OpenFeatureAutoConfiguration.class,
                        OpenFeatureDevUiAutoConfiguration.class, PropertiesFeatureProviderDevUiAutoConfiguration.class))
                .run(context -> assertThat(context.getBean(DevUiModule.class).getPages()).isEmpty());
    }

    @Test
    void whenDevUiMissingThenNothingIsContributed() {
        contextRunner.withClassLoader(new FilteredClassLoader(DevUiModule.class))
                .run(context -> assertThat(context).doesNotHaveBean(PropertiesFeatureProviderDevUiAutoConfiguration.class));
    }

    @Test
    void whenFlagsDefinedThenPageListsThemByKeyWithTheirConditions() {
        contextRunner.run(context -> {
            ModulePage modulePage = context.getBean(DevUiModule.class).getPages().getFirst();
            TablePage page = (TablePage) modulePage.page();
            assertThat(page.getColumns()).containsExactly("Key", "Type", "State", "Value", "Conditions");

            List<TableRow> rows = page.getRows().get();
            assertThat(rows).extracting(TableRow::getId).containsExactly("banner-text", "billing", "reporting");

            assertThat(rows.get(0).getCells()).containsExactly(TableCell.code("banner-text"), TableCell.badge("Value"),
                    TableCell.status(Status.success("Enabled")), TableCell.code("Hello"), TableCell.text("None"));
            assertThat(rows.get(0).getDetails()).isEmpty();

            assertThat(rows.get(1).getCells()).containsExactly(TableCell.code("billing"), TableCell.badge("Boolean"),
                    TableCell.status(Status.neutral("Disabled")), TableCell.code(null), TableCell.text("None"));

            assertThat(rows.get(2).getCells()).containsExactly(TableCell.code("reporting"), TableCell.badge("Boolean"),
                    TableCell.status(Status.success("Enabled")), TableCell.code(null),
                    TableCell.text("Tenants, Application versions, Period, Attribute region"));
            assertThat(rows.get(2).getDetails()).containsExactly(
                    InfoItem.code("Tenants", List.of("acme", "zeppelin")),
                    InfoItem.of("Application versions", "From 2.4.0 until 3.0.0"),
                    InfoItem.of("Period", "Until 2027-03-01T00:00:00Z"),
                    InfoItem.code("Attribute region", List.of("dk")));
        });
    }

}
