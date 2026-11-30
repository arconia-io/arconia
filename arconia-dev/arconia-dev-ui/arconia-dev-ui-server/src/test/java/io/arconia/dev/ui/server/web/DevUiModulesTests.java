package io.arconia.dev.ui.server.web;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;

import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiModule.Library;
import io.arconia.dev.ui.api.TablePage;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiModules}.
 */
@ExtendWith(OutputCaptureExtension.class)
class DevUiModulesTests {

    private final DevUiIcons icons = new DevUiIcons(DevUiImportMap.load());

    @Test
    void modulesComeByOrderAndThenByTitle() {
        DevUiModules modules = new DevUiModules(List.of(module("flyway", "Flyway").build(), module("cache", "cache").build(),
                module("spring-boot", "Spring Boot").order(-100).build()), this.icons);

        assertThat(modules.isEmpty()).isFalse();
        assertThat(modules.all()).extracting(DevUiModule::getId).containsExactly("spring-boot", "cache", "flyway");
        assertThat(modules.find("flyway")).isNotNull();
        assertThat(modules.find("unknown")).isNull();
    }

    @Test
    void thereCanBeNoModules() {
        assertThat(new DevUiModules(List.of(), this.icons).isEmpty()).isTrue();
    }

    @Test
    void moduleWithTheIdentifierOfAnotherIsLeftOut(CapturedOutput output) {
        DevUiModule first = module("cache", "Cache").build();
        DevUiModule second = module("cache", "Other Cache").build();

        DevUiModules modules = new DevUiModules(List.of(second, first), this.icons);

        assertThat(modules.all()).containsExactly(first);
        assertThat(output).contains("The Dev UI module 'Other Cache' is left out because the module 'Cache' has the same identifier 'cache'");
    }

    @Test
    void moduleWithAnUnknownIconGetsAGenericOne(CapturedOutput output) {
        DevUiModule known = module("cache", "Cache").icon("database-zap").build();
        DevUiModule unknown = module("flyway", "Flyway").icon("no-such-icon").build();

        DevUiModules modules = new DevUiModules(List.of(known, unknown), this.icons);

        assertThat(modules.icon(known)).isEqualTo("database-zap");
        assertThat(modules.icon(unknown)).isEqualTo("package");
        assertThat(output).contains("The Dev UI module 'Flyway' is shown with a generic icon because there is no icon named 'no-such-icon'");
    }

    @Test
    void pageOfAModuleIsFoundByItsIdentifier(CapturedOutput output) {
        TablePage caches = TablePage.builder().id("caches").title("Caches").icon("no-such-icon").columns("Cache").rows(List::of).build();
        DevUiModule module = module("cache", "Cache").page(caches).build();
        DevUiModules modules = new DevUiModules(List.of(module), this.icons);

        assertThat(DevUiModules.findPage(module, "caches")).isSameAs(caches);
        assertThat(DevUiModules.findPage(module, "unknown")).isNull();
        assertThat(modules.icon(caches)).isEqualTo("file");
        assertThat(output).contains(
                "The page 'Caches' of the Dev UI module 'Cache' is shown with a generic icon because there is no icon named 'no-such-icon'");
    }

    /**
     * How a version is read is up to {@link LibraryVersion}. The modules only know the versions
     * of the libraries they declare.
     */
    @Test
    void versionIsKnownForTheLibrariesOfTheModules() {
        DevUiModule module = module("spring-boot", "Spring Boot").library("Spring Boot", SpringApplication.class).build();

        DevUiModules modules = new DevUiModules(List.of(module), icons);

        assertThat(modules.version(module.getLibraries().getFirst())).isEqualTo(SpringBootVersion.getVersion());
        assertThat(modules.version(new Library("Spring Context", ApplicationContext.class))).isNull();
    }

    private static DevUiModule.Builder module(String id, String title) {
        return DevUiModule.builder().id(id).title(title);
    }

}
