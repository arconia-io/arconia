package io.arconia.dev.ui.modules.actuator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.actuate.endpoint.web.ExposableWebEndpoint;
import org.springframework.boot.actuate.endpoint.web.PathMappedEndpoints;
import org.springframework.boot.actuate.endpoint.web.WebEndpointHttpMethod;
import org.springframework.boot.actuate.endpoint.web.WebEndpointsSupplier;
import org.springframework.boot.actuate.endpoint.web.WebOperation;
import org.springframework.boot.actuate.endpoint.web.WebOperationRequestPredicate;
import org.springframework.boot.webmvc.autoconfigure.DispatcherServletPath;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import io.arconia.dev.ui.api.CardItem;
import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TableCell;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * What the Dev UI shows about Spring Boot Actuator in the application: where its endpoints
 * are, and which ones the application exposes over HTTP, each with a link to open it.
 * <p>
 * Only the exposed endpoints are listed. Spring Boot doesn't create an endpoint that is not
 * exposed, so there is nothing to tell about the others.
 */
final class ActuatorEndpoints {

    private static final String SERVLET_PATH_TYPE = "org.springframework.boot.webmvc.autoconfigure.DispatcherServletPath";

    private final ApplicationContext applicationContext;

    ActuatorEndpoints(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    /**
     * The path the endpoints are under and, when they have a server of their own, its port.
     */
    List<CardItem> items() {
        PathMappedEndpoints endpoints = applicationContext.getBeanProvider(PathMappedEndpoints.class).getIfAvailable();
        if (endpoints == null) {
            return List.of();
        }
        List<CardItem> items = new ArrayList<>();
        items.add(InfoItem.code("Base path", StringUtils.hasText(endpoints.getBasePath()) ? endpoints.getBasePath() : "/"));
        String managementPort = managementPort();
        if (managementPort != null) {
            items.add(InfoItem.of("Management port", managementPort));
        }
        return items;
    }

    TablePage page() {
        return TablePage.builder()
                .id("endpoints")
                .title("Endpoints")
                .icon("plug")
                .columns("Endpoint", "Path", "Methods")
                .rows(this::rows)
                .build();
    }

    int count() {
        return endpoints().size();
    }

    /**
     * One row for each endpoint, sorted by identifier. An endpoint that answers a GET request
     * at its own path can be opened from the page, so its path is a link.
     */
    private List<TableRow> rows() {
        PathMappedEndpoints paths = applicationContext.getBeanProvider(PathMappedEndpoints.class).getIfAvailable();
        if (paths == null) {
            return List.of();
        }
        String server = server();
        List<TableRow> rows = new ArrayList<>();
        for (ExposableWebEndpoint endpoint : endpoints()) {
            String path = server + Objects.requireNonNullElse(paths.getPath(endpoint.getEndpointId()), "");
            // Sorted by path, then by method, so that the operations of an endpoint read the
            // same on every load.
            TreeSet<String> operations = new TreeSet<>(Comparator.comparing((String operation) -> operation.substring(operation.indexOf(' ') + 1))
                    .thenComparing(Comparator.naturalOrder()));
            TreeSet<String> methods = new TreeSet<>();
            boolean opens = false;
            for (WebOperation operation : endpoint.getOperations()) {
                WebOperationRequestPredicate predicate = operation.getRequestPredicate();
                String operationPath = server + paths.getBasePath() + "/" + predicate.getPath();
                methods.add(predicate.getHttpMethod().name());
                operations.add(predicate.getHttpMethod().name() + " " + operationPath);
                opens = opens || (predicate.getHttpMethod() == WebEndpointHttpMethod.GET && operationPath.equals(path));
            }
            rows.add(TableRow.builder()
                    .id(endpoint.getEndpointId().toString())
                    .cells(List.of(TableCell.text(endpoint.getEndpointId().toString()),
                            opens ? TableCell.link(path, path) : TableCell.text(path),
                            TableCell.text(String.join(", ", methods))))
                    .details(List.of(InfoItem.code("Operations", List.copyOf(operations))))
                    .build());
        }
        return rows;
    }

    private List<ExposableWebEndpoint> endpoints() {
        return applicationContext.getBeanProvider(WebEndpointsSupplier.class).orderedStream()
                .flatMap(supplier -> supplier.getEndpoints().stream())
                .sorted(Comparator.comparing(endpoint -> endpoint.getEndpointId().toString()))
                .toList();
    }

    /**
     * What comes before the path of an endpoint. On the server of the application, it is the
     * servlet path of Spring Web MVC, when there is one, and the result is a path of the
     * application. On a server of their own, the endpoints are at another address, so it is
     * the address of that server on the local machine.
     */
    private String server() {
        String managementPort = managementPort();
        if (managementPort == null) {
            return ClassUtils.isPresent(SERVLET_PATH_TYPE, applicationContext.getClassLoader()) ? ServletPath.prefix(applicationContext) : "";
        }
        Environment environment = applicationContext.getEnvironment();
        boolean secure = environment.getProperty("management.server.ssl.enabled", Boolean.class, false);
        return "%s://localhost:%s%s".formatted(secure ? "https" : "http", managementPort,
                environment.getProperty("management.server.base-path", ""));
    }

    /**
     * The port of the server of the endpoints, when it is not the server of the application.
     * Spring Boot publishes the ports its servers listen on once they have started.
     */
    private @Nullable String managementPort() {
        Environment environment = applicationContext.getEnvironment();
        String managementPort = environment.getProperty("local.management.port");
        return (managementPort != null && !managementPort.equals(environment.getProperty("local.server.port"))) ? managementPort : null;
    }

    /**
     * Only loaded when Spring Web MVC is on the class path.
     */
    private static final class ServletPath {

        static String prefix(ApplicationContext applicationContext) {
            DispatcherServletPath servletPath = applicationContext.getBeanProvider(DispatcherServletPath.class).getIfAvailable();
            return (servletPath != null) ? servletPath.getPrefix() : "";
        }

    }

}
