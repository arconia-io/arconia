package io.arconia.openfeature.autoconfigure.devui;

import java.util.List;

import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.exceptions.FatalError;
import dev.openfeature.sdk.exceptions.GeneralError;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.core.ArconiaDocumentation;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.Status;
import io.arconia.openfeature.TestFeatureProvider;
import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenFeatureDevUiAutoConfiguration}.
 */
class OpenFeatureDevUiAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenFeatureAutoConfiguration.class, OpenFeatureDevUiAutoConfiguration.class));

    @Test
    void whenDevUiAvailableThenModuleIsContributed() {
        contextRunner.run(context -> {
            DevUiModule module = context.getBean(DevUiModule.class);
            assertThat(module.getId()).isEqualTo("openfeature");
            assertThat(module.getTitle()).isEqualTo("OpenFeature");
            assertThat(module.getIcon()).isEqualTo("flag");
            assertThat(module.getPropertiesPrefix()).isEqualTo("arconia.openfeature");
            assertThat(module.getDocumentation()).isEqualTo(ArconiaDocumentation.url("openfeature/"));
            assertThat(module.getLibraries()).extracting(Library::name).containsExactly("OpenFeature Java SDK");
            assertThat(module.getPages()).isEmpty();
        });
    }

    @Test
    void whenDevUiMissingThenModuleIsNotContributed() {
        contextRunner.withClassLoader(new FilteredClassLoader(DevUiModule.class))
                .run(context -> assertThat(context).doesNotHaveBean(OpenFeatureDevUiAutoConfiguration.class));
    }

    @Test
    void whenNoProviderThenCardSaysSo() {
        contextRunner.run(context -> {
            DevUiModule module = context.getBean(DevUiModule.class);
            assertThat(module.getStatus().get()).isEqualTo(Status.neutral("No provider"));
            assertThat(module.getItems().get()).containsExactly(InfoItem.of("Provider", "None: flags evaluate to their default values"));
        });
    }

    @Test
    void whenProviderReadyThenCardShowsItsNameAndState() {
        contextRunner.withBean(FeatureProvider.class, () -> new TestFeatureProvider("test")).run(context -> {
            DevUiModule module = context.getBean(DevUiModule.class);
            assertThat(module.getStatus().get()).isEqualTo(Status.success("Ready"));
            assertThat(module.getItems().get()).containsExactly(InfoItem.code("Provider", "test"), InfoItem.of("State", "Ready"));
        });
    }

    @Test
    void whenProviderFailedThenCardShowsTheError() {
        contextRunner.withBean(FeatureProvider.class, () -> new TestFeatureProvider("test").failingWith(new GeneralError("not reachable")))
                .run(context -> assertThat(context.getBean(DevUiModule.class).getStatus().get()).isEqualTo(Status.error("Error")));
        contextRunner.withBean(FeatureProvider.class, () -> new TestFeatureProvider("test").failingWith(new FatalError("token rejected")))
                .run(context -> assertThat(context.getBean(DevUiModule.class).getStatus().get()).isEqualTo(Status.error("Fatal error")));
    }

    @Test
    void whenCustomizersDefinedThenTheyAddToTheModule() {
        contextRunner.withBean(OpenFeatureDevUiModuleCustomizer.class, () -> module -> module.library("Custom provider", TestFeatureProvider.class))
                .run(context -> assertThat(context.getBean(DevUiModule.class).getLibraries()).extracting(Library::name)
                        .containsExactly("OpenFeature Java SDK", "Custom provider"));
    }

    @Test
    void whenProvidersChainedThenCardShowsTheStateOfEachOne() {
        contextRunner.withBean("first", FeatureProvider.class, () -> new TestFeatureProvider("first").failingWith(new GeneralError("not reachable")))
                .withBean("second", FeatureProvider.class, () -> new TestFeatureProvider("second"))
                .withPropertyValues("arconia.openfeature.provider=first,second")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getStatus().get()).isEqualTo(Status.error("Error"));
                    assertThat(module.getItems().get()).containsExactly(
                            InfoItem.code("Provider", "composite"),
                            InfoItem.of("State", "Error"),
                            InfoItem.of("Chained providers", List.of("first: Error", "second: Ready")));
                });
    }

}
