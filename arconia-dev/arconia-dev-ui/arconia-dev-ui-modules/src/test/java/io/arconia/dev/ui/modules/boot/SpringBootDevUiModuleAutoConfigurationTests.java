package io.arconia.dev.ui.modules.boot;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link SpringBootDevUiModuleAutoConfiguration}.
 */
class SpringBootDevUiModuleAutoConfigurationTests {

    private static final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(SpringBootDevUiModuleAutoConfiguration.class));

    @Test
    void moduleIsContributedInDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("spring-boot");
                    assertThat(module.getTitle()).isEqualTo("Spring Boot");
                    assertThat(module.getOrder()).isNegative();
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Spring Boot", "Spring Framework");
                    assertThat(module.getLibraries().getFirst().type().getPackage().getImplementationVersion())
                            .isEqualTo(SpringBootVersion.getVersion());
                    assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("beans", "auto-configurations");
                    assertThat(module.getPages()).allSatisfy(page -> {
                        assertThat(page.count()).isNotNull();
                        assertThat(page.count().get()).isPositive();
                    });
                    assertThat(module.getItems().get()).isEmpty();
                });
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

}
