package io.arconia.dev.ui.modules.web.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.servlet.FilterRegistration;
import jakarta.servlet.ServletContext;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.web.servlet.AbstractFilterRegistrationBean;
import org.springframework.boot.web.servlet.DelegatingFilterProxyRegistrationBean;
import org.springframework.boot.web.servlet.ServletContextInitializer;
import org.springframework.boot.web.servlet.ServletContextInitializerBeans;
import org.springframework.core.Ordered;
import org.springframework.util.ClassUtils;
import org.springframework.web.context.WebApplicationContext;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.boot.Origins;

/**
 * The page of the Web Server module that lists the servlet filters a request passes through
 * before it reaches the application, in that order, each with the paths it applies to.
 * <p>
 * The filters are the ones registered with the web server. The server doesn't expose their
 * order, which is the order Spring Boot registered them in, so the order comes from Spring
 * Boot.
 */
final class FiltersPage {

    private static final int NEAR = 10_000;

    private final WebApplicationContext applicationContext;

    FiltersPage(WebApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    TablePage page() {
        return TablePage.builder()
                .id("filters")
                .title("Filters")
                .icon("funnel")
                .columns("Position", "Filter", "Class", "URL patterns", "Defined by")
                .filterColumn("Defined by")
                .rows(this::rows)
                .build();
    }

    int count() {
        ServletContext servletContext = this.applicationContext.getServletContext();
        return (servletContext != null) ? servletContext.getFilterRegistrations().size() : 0;
    }

    private List<TableRow> rows() {
        ServletContext servletContext = this.applicationContext.getServletContext();
        if (servletContext == null) {
            return List.of();
        }
        Origins origins = new Origins(this.applicationContext);
        Map<String, AbstractFilterRegistrationBean<?>> registrationBeans = registrationBeans();
        List<String> ordered = List.copyOf(registrationBeans.keySet());
        List<FilterRegistration> registrations = new ArrayList<>(servletContext.getFilterRegistrations().values());
        // A filter that Spring Boot didn't register comes after the ones it did.
        registrations.sort(Comparator.comparingInt((FilterRegistration registration) -> position(ordered, registration.getName()))
                .thenComparing(FilterRegistration::getName, String.CASE_INSENSITIVE_ORDER));
        List<TableRow> rows = new ArrayList<>();
        for (FilterRegistration registration : registrations) {
            AbstractFilterRegistrationBean<?> registrationBean = registrationBeans.get(registration.getName());
            String className = className(registration, registrationBean);
            List<InfoItem> details = new ArrayList<>();
            details.add(InfoItem.code("Class", className));
            if (registrationBean != null) {
                details.add(InfoItem.builder().label("Order").value(order(registrationBean.getOrder())).build());
            }
            if (!registration.getServletNameMappings().isEmpty()) {
                details.add(InfoItem.code("Servlets", List.copyOf(registration.getServletNameMappings())));
            }
            // The position of the filter is a column, so that the order of the filters is
            // visible and the table can be sorted by it again after sorting by another column.
            rows.add(TableRow.builder()
                    .id(registration.getName())
                    .cells(List.of(TableCell.badge(String.valueOf(rows.size() + 1)), TableCell.text(registration.getName()),
                            TableCell.text(shortName(className)),
                            TableCell.text(String.join(", ", registration.getUrlPatternMappings())),
                            TableCell.text(origins.of(className))))
                    .details(details)
                    .build());
        }
        return rows;
    }

    /**
     * The filters as Spring Boot registered them with the web server, by the name it gave them
     * and in the same order. The order comes from Spring Boot itself, using what it uses when
     * the web server starts, so that it is the order actually applied and not one recomputed
     * here. For a filter bean, that is the order of its class, not the order of the method that
     * declares the bean.
     */
    private Map<String, AbstractFilterRegistrationBean<?>> registrationBeans() {
        Map<String, AbstractFilterRegistrationBean<?>> registrationBeans = new LinkedHashMap<>();
        for (ServletContextInitializer initializer : new ServletContextInitializerBeans(this.applicationContext)) {
            if (initializer instanceof AbstractFilterRegistrationBean<?> registrationBean) {
                registrationBeans.putIfAbsent(registrationBean.getFilterName(), registrationBean);
            }
        }
        return registrationBeans;
    }

    private static int position(List<String> ordered, String name) {
        int position = ordered.indexOf(name);
        return (position >= 0) ? position : Integer.MAX_VALUE;
    }

    /**
     * The class of a filter as the web server knows it. For a filter that only delegates
     * requests to a bean, as the Spring Security filter does, it is the class of that bean,
     * which is registered under the bean name.
     */
    private @Nullable String className(FilterRegistration registration, @Nullable AbstractFilterRegistrationBean<?> registrationBean) {
        if (registrationBean instanceof DelegatingFilterProxyRegistrationBean && this.applicationContext.containsBean(registration.getName())) {
            Class<?> type = this.applicationContext.getType(registration.getName());
            if (type != null) {
                return ClassUtils.getUserClass(type).getName();
            }
        }
        return registration.getClassName();
    }

    /**
     * An order in a developer's terms: a value close to either end is written relative to that
     * end, as in code.
     */
    static String order(int order) {
        if (order <= Ordered.HIGHEST_PRECEDENCE + NEAR) {
            int distance = order - Ordered.HIGHEST_PRECEDENCE;
            return (distance == 0) ? "Highest precedence" : "Highest precedence + " + distance;
        }
        if (order >= Ordered.LOWEST_PRECEDENCE - NEAR) {
            int distance = Ordered.LOWEST_PRECEDENCE - order;
            return (distance == 0) ? "Lowest precedence" : "Lowest precedence - " + distance;
        }
        return String.valueOf(order);
    }

    private static String shortName(@Nullable String className) {
        return (className != null) ? ClassUtils.getShortName(className) : "";
    }

}
