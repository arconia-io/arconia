package io.arconia.dev.ui.modules.webmvc;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.springframework.context.ApplicationContext;
import org.springframework.util.ClassUtils;
import org.springframework.util.ObjectUtils;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.handler.MappedInterceptor;
import org.springframework.web.servlet.handler.WebRequestHandlerInterceptorAdapter;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.boot.Origins;

/**
 * The page of the Spring Web MVC module that lists the interceptors a request passes through
 * around the controller that handles it, in that order, each with the paths it applies to.
 * <p>
 * The interceptors belong to the handler mapping of the controllers of the application, which
 * are the ones a developer registers with a {@code WebMvcConfigurer}. Another mapping can have
 * its own interceptors, such as the mapping of the Spring Boot Actuator endpoints.
 */
final class InterceptorsPage {

    static final String ALL_PATHS = "All paths";

    private static final String ADAPTED_FIELD = "requestInterceptor";

    private final ApplicationContext applicationContext;

    InterceptorsPage(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    TablePage page() {
        return TablePage.builder()
                .id("interceptors")
                .title("Interceptors")
                .icon("between-horizontal-start")
                .columns("Position", "Interceptor", "Path patterns", "Defined by")
                .filterColumn("Defined by")
                .rows(this::rows)
                .build();
    }

    int count() {
        return interceptors().length;
    }

    private HandlerInterceptor[] interceptors() {
        RequestMappingHandlerMapping mapping = WebMvcSupport.requestMapping(this.applicationContext);
        HandlerInterceptor[] interceptors = (mapping != null) ? mapping.getAdaptedInterceptors() : null;
        return (interceptors != null) ? interceptors : new HandlerInterceptor[0];
    }

    /**
     * The position of an interceptor is a column, as for the filters, so that the order is
     * visible and the table can be sorted by it again. An interceptor registered for some paths
     * shows them, and the paths it excludes are in its details.
     */
    private List<TableRow> rows() {
        Origins origins = new Origins(this.applicationContext);
        List<TableRow> rows = new ArrayList<>();
        for (HandlerInterceptor registered : interceptors()) {
            MappedInterceptor mapped = (registered instanceof MappedInterceptor mappedInterceptor) ? mappedInterceptor : null;
            HandlerInterceptor interceptor = (mapped != null) ? mapped.getInterceptor() : registered;
            String className = ClassUtils.getUserClass(adapted(interceptor)).getName();
            String[] includes = (mapped != null) ? mapped.getIncludePathPatterns() : null;
            String[] excludes = (mapped != null) ? mapped.getExcludePathPatterns() : null;
            List<InfoItem> details = new ArrayList<>();
            details.add(InfoItem.code("Class", className));
            if (!ObjectUtils.isEmpty(excludes)) {
                details.add(InfoItem.code("Excluded path patterns", List.of(excludes)));
            }
            int position = rows.size() + 1;
            rows.add(TableRow.builder()
                    .id(position + " " + className)
                    .cells(List.of(TableCell.badge(String.valueOf(position)), TableCell.text(ClassUtils.getShortName(className)),
                            TableCell.text(ObjectUtils.isEmpty(includes) ? ALL_PATHS : String.join(", ", includes)),
                            TableCell.text(origins.of(className))))
                    .details(details)
                    .build());
        }
        return rows;
    }

    /**
     * The interceptor a row represents. Spring MVC wraps a web request interceptor, such as the
     * one that keeps the JPA entity manager open while the view is rendered, in an adapter. The
     * adapter is the same class for all of them and has no accessor for what it wraps, so the
     * wrapped interceptor is read from the field of the adapter. When that fails, the adapter
     * is shown under its own name.
     */
    private static Object adapted(HandlerInterceptor interceptor) {
        if (interceptor instanceof WebRequestHandlerInterceptorAdapter adapter) {
            try {
                Field field = ReflectionUtils.findField(WebRequestHandlerInterceptorAdapter.class, ADAPTED_FIELD);
                if (field != null) {
                    ReflectionUtils.makeAccessible(field);
                    Object requestInterceptor = ReflectionUtils.getField(field, adapter);
                    if (requestInterceptor != null) {
                        return requestInterceptor;
                    }
                }
            } catch (RuntimeException ex) {
                // Fall back to the adapter itself.
            }
        }
        return interceptor;
    }

}
