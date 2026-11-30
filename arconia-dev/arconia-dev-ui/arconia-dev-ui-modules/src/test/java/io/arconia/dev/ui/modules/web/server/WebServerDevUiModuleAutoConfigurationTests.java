package io.arconia.dev.ui.modules.web.server;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.context.annotation.Configuration;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.InfoItem;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link WebServerDevUiModuleAutoConfiguration}.
 */
class WebServerDevUiModuleAutoConfigurationTests {

    private static final WebApplicationContextRunner contextRunner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(WebServerDevUiModuleAutoConfiguration.class));

    /**
     * The port is only known when a server is listening, and this application context has
     * none.
     */
    @Test
    void moduleIsContributedInDevModeToAServletWebApplication() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    DevUiModule module = context.getBean(DevUiModule.class);
                    assertThat(module.getId()).isEqualTo("web-server");
                    assertThat(module.getTitle()).isEqualTo("Web Server");
                    assertThat(module.getIcon()).isEqualTo("server");
                    assertThat(module.getPropertiesPrefix()).isEqualTo("server");
                    assertThat(module.getLibraries()).isEmpty();
                    assertThat(module.getPages()).extracting(page -> page.page().getId()).containsExactly("filters", "servlets");
                    assertThat(module.getItems().get()).extracting(CardItem::getLabel).containsExactly("Server", "Context path");
                });
    }

    /**
     * The protocol is shown as the application configures it.
     */
    @Test
    void protocolTellsWhetherTheServerSpeaksHttpsAndHttp2() {
        contextRunner
                .withUserConfiguration(ServerPropertiesConfiguration.class)
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(protocols(context.getBean(DevUiModule.class))).containsExactly("HTTP"));
        contextRunner
                .withUserConfiguration(ServerPropertiesConfiguration.class)
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withPropertyValues("server.ssl.bundle=shop", "server.http2.enabled=true")
                .run(context -> assertThat(protocols(context.getBean(DevUiModule.class))).containsExactly("HTTPS", "HTTP/2"));
    }

    private static List<String> protocols(DevUiModule module) {
        return module.getItems().get().stream()
                .filter(item -> item.getLabel().equals("Protocol"))
                .map(InfoItem.class::cast)
                .flatMap(item -> item.getValues().stream())
                .toList();
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(ServerProperties.class)
    static class ServerPropertiesConfiguration {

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
                .withConfiguration(AutoConfigurations.of(WebServerDevUiModuleAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

    @Test
    void moduleIsNotContributedWithoutTheWebServerSupportOfSpringBoot() {
        contextRunner
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .withClassLoader(new FilteredClassLoader("org.springframework.boot.web.server"))
                .run(context -> assertThat(context).doesNotHaveBean(DevUiModule.class));
    }

}
