package io.arconia.dev.ui.modules.webmvc;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.DevUiModule.Library;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link WebMvcDevUiModuleAutoConfiguration}.
 */
class WebMvcDevUiModuleAutoConfigurationTests {

    private static final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DispatcherServletAutoConfiguration.class, WebMvcDevUiModuleAutoConfiguration.class));

    @Test
    void moduleIsContributedInDevModeToAnApplicationWithSpringWebMvc() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.mvc.servlet.path=/api")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("spring-web-mvc");
                    assertThat(module.getTitle()).isEqualTo("Spring Web MVC");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("spring.mvc");
                    assertThat(module.getLibraries()).extracting(Library::name).containsExactly("Spring Web MVC");
                    assertThat(module.getPages()).extracting(page -> page.page().getId())
                            .containsExactly("request-mappings", "exception-handlers", "interceptors", "cors", "message-converters");
                    assertThat(module.getItems().get()).extracting(CardItem::getLabel).containsExactly("Servlet path");
                });
    }

    /**
     * Spring Web MVC handles every path of the application by default, and the card doesn't
     * show a servlet path in that case.
     */
    @Test
    void servletPathIsNotToldWhenItIsTheWholeOfTheApplication() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).isEmpty());
    }

    /**
     * Problem details and API versioning are off unless the application turns them on, and
     * the card leaves them out while they are off.
     */
    @Test
    void problemDetailsAndApiVersioningAreNotToldUnlessTheApplicationTurnsThemOn() {
        contextRunner
                .withConfiguration(AutoConfigurations.of(WebMvcAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context.getBean(DevUiModule.class).getItems().get()).extracting(CardItem::getLabel)
                        .doesNotContain("Problem details", "API versioning"));
    }

    /**
     * The card shows where a request carries the API version, as configured in the properties.
     */
    @Test
    void problemDetailsAndApiVersioningAreToldWhenTheApplicationTurnsThemOn() {
        contextRunner
                .withConfiguration(AutoConfigurations.of(WebMvcAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("spring.mvc.problemdetails.enabled=true", "spring.mvc.apiversion.use.header=X-API-Version",
                        "spring.mvc.apiversion.use.query-parameter=version")
                .run(context -> {
                    assertThat(values(context.getBean(DevUiModule.class), "Problem details")).containsExactly("Enabled");
                    assertThat(values(context.getBean(DevUiModule.class), "API versioning"))
                            .containsExactly("Header X-API-Version", "Query parameter version");
                });
    }

    private static List<String> values(DevUiModule module, String label) {
        return module.getItems().get().stream()
                .filter(item -> item.getLabel().equals(label))
                .map(InfoItem.class::cast)
                .flatMap(item -> item.getValues().stream())
                .toList();
    }

    @Test
    void moduleIsNotContributedOutsideDevMode() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=prod")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedToAnApplicationThatIsNotAWebApplication() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(WebMvcDevUiModuleAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedWithoutTheMappingDescriptionsOfSpringBoot() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader("org.springframework.boot.actuate.web.mappings"))
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

}
