package io.arconia.dev.ui.modules.web.server;

import jakarta.servlet.ServletContext;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.boot.web.servlet.AbstractFilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.web.context.WebApplicationContext;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.modules.web.server.WebServerItems.Server;

/**
 * Contributes the Web Server module to the Dev UI.
 */
@AutoConfiguration
@ConditionalOnDevMode
@ConditionalOnWebApplication(type = Type.SERVLET)
@ConditionalOnClass({ ServletContext.class, WebServerApplicationContext.class, AbstractFilterRegistrationBean.class })
@Incubating
public final class WebServerDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule webServerDevUiModule(WebApplicationContext applicationContext, ObjectProvider<ServerProperties> serverProperties) {
        WebServerItems webServer = new WebServerItems(applicationContext, serverProperties);
        FiltersPage filters = new FiltersPage(applicationContext);
        ServletsPage servlets = new ServletsPage(applicationContext);
        DevUiModule.Builder module = DevUiModule.builder()
                .id("web-server")
                .title("Web Server")
                .description("Spring Boot runs servlet web applications on an embedded web server, such as Tomcat or Jetty, with no separate deployment.")
                .icon("server")
                .documentation("https://docs.spring.io/spring-boot/reference/web/servlet.html")
                .propertiesPrefix("server")
                .items(webServer::items)
                .page(filters.page(), filters::count)
                .page(servlets.page(), servlets::count);
        Server server = webServer.server();
        if (server != null && server.type() != null) {
            module.library(server.name(), server.type());
        }
        return module.build();
    }

}
