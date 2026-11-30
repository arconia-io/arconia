package io.arconia.dev.ui.modules.webmvc;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletPath;
import org.springframework.boot.webmvc.autoconfigure.WebMvcProperties;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.accept.ApiVersionStrategy;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;

/**
 * What the card of the Spring Web MVC module shows about how Spring Web MVC is set up for the
 * application: its servlet path, when the application sets one, whether errors are returned as
 * problem details, and whether the API is versioned.
 */
final class WebMvcItems {

    private final WebApplicationContext applicationContext;

    private final ObjectProvider<DispatcherServletPath> dispatcherServletPath;

    WebMvcItems(WebApplicationContext applicationContext, ObjectProvider<DispatcherServletPath> dispatcherServletPath) {
        this.applicationContext = applicationContext;
        this.dispatcherServletPath = dispatcherServletPath;
    }

    List<CardItem> items() {
        List<CardItem> items = new ArrayList<>();
        DispatcherServletPath servletPath = this.dispatcherServletPath.getIfUnique();
        String path = (servletPath != null) ? servletPath.getPath() : "";
        if (!path.isEmpty() && !path.equals("/")) {
            items.add(InfoItem.code("Servlet path", path));
        }
        // Errors are returned as problem details by a dedicated handler, which Spring Boot adds
        // on request and which an application can also define itself. Neither feature is on
        // unless the application turns it on, so the card only shows it when it is.
        if (this.applicationContext.getBeanNamesForType(ResponseEntityExceptionHandler.class, false, false).length > 0) {
            items.add(InfoItem.of("Problem details", "Enabled"));
        }
        List<String> apiVersioning = apiVersioning();
        if (!apiVersioning.isEmpty()) {
            items.add(InfoItem.builder().label("API versioning").values(apiVersioning).build());
        }
        return items;
    }

    /**
     * Whether requests carry the version of the API they target, and where, when the
     * application configures that with Spring Boot properties. An application can also set it
     * up in code, and then the card only knows that it is on.
     */
    private List<String> apiVersioning() {
        if (this.applicationContext.getBeanProvider(ApiVersionStrategy.class).getIfUnique() == null) {
            return List.of();
        }
        List<String> sources = new ArrayList<>();
        WebMvcProperties properties = this.applicationContext.getBeanProvider(WebMvcProperties.class).getIfUnique();
        if (properties != null) {
            WebMvcProperties.Apiversion.Use use = properties.getApiversion().getUse();
            if (StringUtils.hasText(use.getHeader())) {
                sources.add("Header " + use.getHeader());
            }
            if (StringUtils.hasText(use.getQueryParameter())) {
                sources.add("Query parameter " + use.getQueryParameter());
            }
            if (use.getPathSegment() != null) {
                sources.add("Path segment " + use.getPathSegment());
            }
            if (!CollectionUtils.isEmpty(use.getMediaTypeParameter())) {
                sources.add("Media type parameter");
            }
        }
        return sources.isEmpty() ? List.of("Enabled") : sources;
    }

}
