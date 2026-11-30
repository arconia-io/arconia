package io.arconia.dev.ui.modules.webmvc;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.web.mappings.HandlerMethodDescription;
import org.springframework.boot.webmvc.actuate.web.mappings.DispatcherServletMappingDescription;
import org.springframework.boot.webmvc.actuate.web.mappings.DispatcherServletMappingDetails;
import org.springframework.boot.webmvc.actuate.web.mappings.DispatcherServletsMappingDescriptionProvider;
import org.springframework.boot.webmvc.actuate.web.mappings.HandlerFunctionDescription;
import org.springframework.boot.webmvc.actuate.web.mappings.RequestMappingConditionsDescription;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletPath;
import org.springframework.context.ApplicationContext;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RequestMethod;

import io.arconia.dev.ui.api.BadgeEmphasis;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.boot.Origins;

/**
 * The page of the Spring Web MVC module that lists the requests the application handles: each
 * path with its handler, its HTTP methods, and whether the application or one of its libraries
 * defines it.
 * <p>
 * The mappings are the ones Spring Boot describes for its {@code mappings} endpoint: controller
 * methods, functional routes, and paths mapped directly to a handler, such as the paths of
 * static resources.
 */
final class RequestMappingsPage {

    static final String ANY_METHOD = "Any";

    private static final String LAMBDA_MARKER = "$$Lambda";

    private final DispatcherServletsMappingDescriptionProvider mappings = new DispatcherServletsMappingDescriptionProvider();

    private final ApplicationContext applicationContext;

    private final ObjectProvider<DispatcherServletPath> dispatcherServletPath;

    RequestMappingsPage(ApplicationContext applicationContext, ObjectProvider<DispatcherServletPath> dispatcherServletPath) {
        this.applicationContext = applicationContext;
        this.dispatcherServletPath = dispatcherServletPath;
    }

    TablePage page() {
        return TablePage.builder()
                .id("request-mappings")
                .title("Request mappings")
                .icon("route")
                .columns("Path", "Method", "Handler", "Defined by")
                .filterColumn("Defined by")
                .rows(this::rows)
                .build();
    }

    /**
     * How many rows the page has: one for each path and each method of each mapping. Counting
     * doesn't look up who defines the mapping or its details.
     */
    int count() {
        int count = 0;
        for (List<DispatcherServletMappingDescription> descriptions : this.mappings.describeMappings(this.applicationContext).values()) {
            for (DispatcherServletMappingDescription description : descriptions) {
                RequestMappingConditionsDescription conditions = conditions(description);
                count += paths(description, conditions).size() * methods(conditions).size();
            }
        }
        return count;
    }

    /**
     * A mapping for several paths or several methods gets a row for each combination, since a
     * developer looks for a path and a method. The mappings of the application come first,
     * since they are the ones a developer works on, followed by the mappings of its libraries.
     * Each group is sorted by path and then by method, in the order Spring lists the methods.
     */
    private List<TableRow> rows() {
        Origins origins = new Origins(this.applicationContext);
        Map<String, List<DispatcherServletMappingDescription>> servlets = this.mappings.describeMappings(this.applicationContext);
        DispatcherServletPath servletPath = (servlets.size() == 1) ? this.dispatcherServletPath.getIfUnique() : null;
        List<Mapping> found = new ArrayList<>();
        servlets.forEach((servlet, descriptions) -> {
            for (DispatcherServletMappingDescription description : descriptions) {
                DispatcherServletMappingDetails details = description.getDetails();
                RequestMappingConditionsDescription conditions = conditions(description);
                Set<String> paths = paths(description, conditions);
                List<@Nullable RequestMethod> methods = methods(conditions);
                String origin = origins.of(handlerClass(details));
                String handler = handler(description, details);
                List<InfoItem> items = details(description, details, conditions, (servlets.size() > 1) ? servlet : null);
                for (String path : paths) {
                    for (RequestMethod method : methods) {
                        found.add(new Mapping(path, method, conditions, handler, origin, items));
                    }
                }
            }
        });
        found.sort(Comparator.comparing((Mapping mapping) -> !Origins.APPLICATION.equals(mapping.origin()))
                .thenComparing(Mapping::path, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(mapping -> (mapping.method() != null) ? mapping.method().ordinal() : -1));
        Set<String> ids = new HashSet<>();
        return found.stream().map(mapping -> mapping.row(ids, servletPath)).toList();
    }

    private static @Nullable RequestMappingConditionsDescription conditions(DispatcherServletMappingDescription description) {
        DispatcherServletMappingDetails details = description.getDetails();
        return (details != null) ? details.getRequestMappingConditions() : null;
    }

    /**
     * The paths of a mapping: the ones its conditions name, or else Spring's own description of
     * it.
     */
    private static Set<String> paths(DispatcherServletMappingDescription description, @Nullable RequestMappingConditionsDescription conditions) {
        return (conditions != null && !conditions.getPatterns().isEmpty()) ? new TreeSet<>(conditions.getPatterns())
                : Set.of(description.getPredicate());
    }

    /**
     * The methods of a mapping, in the order Spring lists them, or a single unknown method when
     * the mapping names none.
     */
    private static List<@Nullable RequestMethod> methods(@Nullable RequestMappingConditionsDescription conditions) {
        List<@Nullable RequestMethod> methods = new ArrayList<>();
        if (conditions != null) {
            methods.addAll(conditions.getMethods().stream().sorted().toList());
        }
        if (methods.isEmpty()) {
            methods.add(null);
        }
        return methods;
    }

    /**
     * A path with its handler, for one HTTP method. The method is not known for a functional
     * route or a path mapped directly to a handler.
     */
    private record Mapping(String path, @Nullable RequestMethod method, @Nullable RequestMappingConditionsDescription conditions,
            String handler, String origin, List<InfoItem> details) {

        TableRow row(Set<String> ids, @Nullable DispatcherServletPath servletPath) {
            // A row is identified by its method, when it has one, and its path. Two mappings
            // can share both, as when they differ by what they consume.
            return TableRow.builder()
                    .id(WebMvcSupport.uniqueId(ids, (this.conditions != null) ? methodName() + " " + this.path : this.path))
                    .cells(List.of(pathCell(servletPath), methodCell(), TableCell.text(this.handler), TableCell.text(this.origin)))
                    .details(this.details)
                    .build();
        }

        private String methodName() {
            return (this.method != null) ? this.method.name() : ANY_METHOD;
        }

        /**
         * The path is a link when opening it in a browser sends the request the mapping
         * expects: a GET of a path without variables or wildcards, with no required header or
         * parameter, and without a content type to consume, since a browser sends no body. A
         * content type to produce is fine, because a browser accepts any. The path starts from the path of the dispatcher servlet, which is only
         * known when there is a single one.
         */
        private TableCell pathCell(@Nullable DispatcherServletPath servletPath) {
            boolean browsable = this.method == RequestMethod.GET && this.conditions != null && this.conditions.getHeaders().isEmpty()
                    && this.conditions.getParams().isEmpty() && this.conditions.getConsumes().isEmpty() && this.path.startsWith("/")
                    && this.path.chars().noneMatch(character -> "{*?".indexOf(character) >= 0);
            return (browsable && servletPath != null) ? TableCell.link(this.path, servletPath.getRelativePath(this.path))
                    : TableCell.text(this.path);
        }

        /**
         * The method as a badge whose emphasis grows with how much the method changes: none for
         * a read-only method, a little for GET, the most for DELETE.
         */
        private TableCell methodCell() {
            if (this.conditions == null) {
                return TableCell.text("");
            }
            if (this.method == null) {
                return TableCell.badge(ANY_METHOD);
            }
            return TableCell.badge(this.method.name(), switch (this.method) {
                case GET -> BadgeEmphasis.LOW;
                case POST -> BadgeEmphasis.MEDIUM;
                case PUT, PATCH -> BadgeEmphasis.HIGH;
                case DELETE -> BadgeEmphasis.HIGHEST;
                default -> BadgeEmphasis.NONE;
            });
        }

    }

    private static List<InfoItem> details(DispatcherServletMappingDescription description, @Nullable DispatcherServletMappingDetails details,
            @Nullable RequestMappingConditionsDescription conditions, @Nullable String servlet) {
        List<InfoItem> items = new ArrayList<>();
        HandlerMethodDescription method = (details != null) ? details.getHandlerMethod() : null;
        HandlerFunctionDescription function = (details != null) ? details.getHandlerFunction() : null;
        if (method != null) {
            items.add(InfoItem.code("Handler method", method.getClassName() + "#" + method.getName()));
        } else if (function != null) {
            items.add(InfoItem.code("Handler function", function.getClassName()));
        } else {
            items.add(InfoItem.code("Handler", description.getHandler()));
        }
        // Spring's description of the mapping as a whole is not shown. It repeats the path, the
        // methods and the media types, which the row and its details already show.
        if (conditions != null) {
            WebMvcSupport.addCode(items, "Consumes", conditions.getConsumes().stream()
                    .map(expression -> (expression.isNegated() ? "!" : "") + expression.getMediaType()).toList());
            WebMvcSupport.addCode(items, "Produces", conditions.getProduces().stream()
                    .map(expression -> (expression.isNegated() ? "!" : "") + expression.getMediaType()).toList());
            WebMvcSupport.addCode(items, "Headers", conditions.getHeaders().stream().map(RequestMappingsPage::expression).toList());
            WebMvcSupport.addCode(items, "Parameters", conditions.getParams().stream().map(RequestMappingsPage::expression).toList());
        }
        if (servlet != null) {
            items.add(InfoItem.code("Dispatcher servlet", servlet));
        }
        return items;
    }

    private static String expression(RequestMappingConditionsDescription.NameValueExpressionDescription expression) {
        String name = (expression.isNegated() ? "!" : "") + expression.getName();
        return (expression.getValue() != null) ? name + "=" + expression.getValue() : name;
    }

    /**
     * The handler of a mapping, short enough for the table: the controller method, the class
     * that holds a function, or Spring's name for the handler.
     */
    private static String handler(DispatcherServletMappingDescription description, @Nullable DispatcherServletMappingDetails details) {
        HandlerMethodDescription method = (details != null) ? details.getHandlerMethod() : null;
        if (method != null) {
            return ClassUtils.getShortName(method.getClassName()) + "#" + method.getName();
        }
        HandlerFunctionDescription function = (details != null) ? details.getHandlerFunction() : null;
        if (function != null) {
            return ClassUtils.getShortName(withoutLambda(function.getClassName())) + " (function)";
        }
        // A handler that a path is mapped to directly is shown as Spring describes it. For the
        // static resources handler, that description ends with their locations in brackets. The
        // table shows the part before, and the details of the row show all of it.
        String handler = description.getHandler();
        int bracket = handler.indexOf(" [");
        return (bracket > 0) ? handler.substring(0, bracket) : handler;
    }

    private static @Nullable String handlerClass(@Nullable DispatcherServletMappingDetails details) {
        if (details == null) {
            return null;
        }
        if (details.getHandlerMethod() != null) {
            return details.getHandlerMethod().getClassName();
        }
        return (details.getHandlerFunction() != null) ? withoutLambda(details.getHandlerFunction().getClassName()) : null;
    }

    /**
     * The name of the class a function was written in, taken from the name the JVM gives the
     * function itself.
     */
    private static String withoutLambda(String className) {
        int lambda = className.indexOf(LAMBDA_MARKER);
        return (lambda >= 0) ? className.substring(0, lambda) : className;
    }

}
