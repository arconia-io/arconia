package io.arconia.dev.ui.modules.neo4j;

import java.net.URI;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.neo4j.autoconfigure.Neo4jAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.InfoItem;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link Neo4jDevUiModuleAutoConfiguration}.
 */
class Neo4jDevUiModuleAutoConfigurationTests {

    private static final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(Neo4jAutoConfiguration.class, Neo4jDevUiModuleAutoConfiguration.class));

    @Test
    void moduleIsContributedInDevModeToAnApplicationWithADriver() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.neo4j.uri=bolt://graph.example.com:7687")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("neo4j");
                    assertThat(module.getTitle()).isEqualTo("Neo4j");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("spring.neo4j");
                    assertThat(module.getPages()).isEmpty();
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Neo4j Java Driver");
                    // An unencrypted connection says nothing about encryption.
                    List<CardItem> items = module.getItems().get();
                    assertThat(items).extracting(CardItem::getLabel).containsExactly("Server");
                    assertThat(((InfoItem) items.getFirst()).getValues()).containsExactly("bolt://graph.example.com:7687");
                });
    }

    @Test
    void encryptionIsShownWhenTheDriverEncryptsTheConnection() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.neo4j.uri=neo4j+s://graph.example.com:7687")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).extracting(CardItem::getLabel)
                        .containsExactly("Server", "Encryption"));
    }

    @Test
    void userInfoIsLeftOutOfTheServer() {
        assertThat(Neo4jItems.withoutUserInfo(URI.create("neo4j://admin:secret@graph.example.com:7687?policy=europe")))
                .isEqualTo("neo4j://graph.example.com:7687?policy=europe");
        assertThat(Neo4jItems.withoutUserInfo(URI.create("bolt://graph.example.com:7687"))).isEqualTo("bolt://graph.example.com:7687");
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedToAnApplicationWithoutADriver() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(Neo4jDevUiModuleAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

}
