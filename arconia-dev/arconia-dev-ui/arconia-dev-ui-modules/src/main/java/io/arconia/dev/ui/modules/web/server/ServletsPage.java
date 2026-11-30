package io.arconia.dev.ui.modules.web.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletRegistration;

import org.springframework.util.ClassUtils;
import org.springframework.web.context.WebApplicationContext;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.boot.Origins;

/**
 * The page of the Web Server module that lists the servlets registered with the web server,
 * each with the paths it handles: the Spring Web MVC servlet, and the ones that libraries add.
 */
final class ServletsPage {

    private final WebApplicationContext applicationContext;

    ServletsPage(WebApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    TablePage page() {
        return TablePage.builder()
                .id("servlets")
                .title("Servlets")
                .icon("square-code")
                .columns("Servlet", "Class", "Mappings", "Defined by")
                .filterColumn("Defined by")
                .rows(this::rows)
                .build();
    }

    int count() {
        ServletContext servletContext = this.applicationContext.getServletContext();
        return (servletContext != null) ? servletContext.getServletRegistrations().size() : 0;
    }

    private List<TableRow> rows() {
        ServletContext servletContext = this.applicationContext.getServletContext();
        if (servletContext == null) {
            return List.of();
        }
        Origins origins = new Origins(this.applicationContext);
        List<ServletRegistration> registrations = new ArrayList<>(servletContext.getServletRegistrations().values());
        registrations.sort(Comparator.comparing(ServletRegistration::getName, String.CASE_INSENSITIVE_ORDER));
        List<TableRow> rows = new ArrayList<>();
        for (ServletRegistration registration : registrations) {
            String className = registration.getClassName();
            rows.add(TableRow.builder()
                    .id(registration.getName())
                    .cells(registration.getName(), (className != null) ? ClassUtils.getShortName(className) : "",
                            String.join(", ", registration.getMappings()), origins.of(className))
                    .details((className != null)
                            ? List.of(InfoItem.code("Class", className)) : List.of())
                    .build());
        }
        return rows;
    }

}
