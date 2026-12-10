package io.arconia.docling.autoconfigure.devui;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.core.ArconiaDocumentation;
import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.LinkItem;
import io.arconia.docling.autoconfigure.DoclingAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DoclingDevUiAutoConfiguration}.
 */
class DoclingDevUiAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RestClientAutoConfiguration.class, DoclingAutoConfiguration.class,
                    DoclingDevUiAutoConfiguration.class));

    @Test
    void moduleIsContributedToAnApplicationWithTheDevUi() {
        contextRunner.run(context -> {
            DevUiModule module = context.getBean(DevUiModule.class);
            assertThat(module.getId()).isEqualTo("docling");
            assertThat(module.getTitle()).isEqualTo("Docling");
            assertThat(module.getIcon()).isEqualTo("origami");
            assertThat(module.getPropertiesPrefix()).isEqualTo("arconia.docling");
            assertThat(module.getDocumentation()).isEqualTo(ArconiaDocumentation.url("integrations/docling/"));
            assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Docling Java");
            assertThat(module.getPages()).isEmpty();
            assertThat(module.getStatus().get()).isNull();
        });
    }

    @Test
    void moduleIsNotContributedWithoutTheDevUi() {
        contextRunner
                .withClassLoader(new FilteredClassLoader(DevUiModule.class))
                .run(context -> assertThat(context).doesNotHaveBean(DoclingDevUiAutoConfiguration.class));
    }

    @Test
    void cardTellsTheServerTheApplicationTalksTo() {
        contextRunner.run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).containsExactly(
                InfoItem.code("Server", "http://localhost:5001"),
                LinkItem.of("OpenAPI", "http://localhost:5001/docs")));
    }

    @Test
    void cardTellsHowTheApplicationAuthenticatesWithoutItsCredentials() {
        contextRunner
                .withPropertyValues("arconia.docling.base-url=https://user:s3cret@docling.example.com/serve",
                        "arconia.docling.api-key=k3y", "arconia.docling.bearer-token=t0ken")
                .run(context -> {
                    List<CardItem> items = context.getBean(DevUiModule.class).getItems().get();

                    assertThat(items).containsExactly(
                            InfoItem.code("Server", "https://docling.example.com/serve"),
                            InfoItem.of("Authentication", List.of("API key", "Bearer token")),
                            LinkItem.of("OpenAPI", "https://docling.example.com/serve/docs"));
                    assertThat(items.toString()).doesNotContain("s3cret", "k3y", "t0ken");
                });
    }

    @Test
    void cardTellsOneWayOfAuthenticatingWhenOnlyThatOneIsSet() {
        contextRunner
                .withPropertyValues("arconia.docling.bearer-token=t0ken")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get())
                        .contains(InfoItem.of("Authentication", "Bearer token")));
    }

}
