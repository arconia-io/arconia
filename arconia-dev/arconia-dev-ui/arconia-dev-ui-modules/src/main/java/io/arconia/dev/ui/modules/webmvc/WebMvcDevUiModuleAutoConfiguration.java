package io.arconia.dev.ui.modules.webmvc;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.web.mappings.MappingDescriptionProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.boot.webmvc.actuate.web.mappings.DispatcherServletsMappingDescriptionProvider;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletPath;
import org.springframework.context.annotation.Bean;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.DispatcherServlet;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Contributes the Spring Web MVC module to the Dev UI.
 */
@AutoConfiguration(afterName = "org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration")
@ConditionalOnDevMode
@ConditionalOnWebApplication(type = Type.SERVLET)
@ConditionalOnClass({ DispatcherServlet.class, DispatcherServletsMappingDescriptionProvider.class, MappingDescriptionProvider.class })
@ConditionalOnBean(DispatcherServlet.class)
@Incubating
public final class WebMvcDevUiModuleAutoConfiguration {

    @Bean
    DevUiModule webMvcDevUiModule(WebApplicationContext applicationContext, ObjectProvider<DispatcherServletPath> dispatcherServletPath) {
        WebMvcItems webMvc = new WebMvcItems(applicationContext, dispatcherServletPath);
        RequestMappingsPage requestMappings = new RequestMappingsPage(applicationContext, dispatcherServletPath);
        ExceptionHandlersPage exceptionHandlers = new ExceptionHandlersPage(applicationContext);
        InterceptorsPage interceptors = new InterceptorsPage(applicationContext);
        CorsPage cors = new CorsPage(applicationContext);
        MessageConvertersPage messageConverters = new MessageConvertersPage(applicationContext);
        return DevUiModule.builder()
                .id("spring-web-mvc")
                .title("Spring Web MVC")
                .description("Spring Web MVC is the web framework of the Spring Framework built on the Servlet API, handling HTTP requests with controllers.")
                .icon("globe")
                .documentation("https://docs.spring.io/spring-framework/reference/web/webmvc.html")
                .propertiesPrefix("spring.mvc")
                .library("Spring Web MVC", DispatcherServlet.class)
                .items(webMvc::items)
                .page(requestMappings.page(), requestMappings::count)
                .page(exceptionHandlers.page(), exceptionHandlers::count)
                .page(interceptors.page(), interceptors::count)
                .page(cors.page(), cors::count)
                .page(messageConverters.page(), messageConverters::count)
                .build();
    }

}
