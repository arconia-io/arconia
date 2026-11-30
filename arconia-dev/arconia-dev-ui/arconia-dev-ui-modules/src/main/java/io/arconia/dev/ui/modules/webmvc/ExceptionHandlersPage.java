package io.arconia.dev.ui.modules.webmvc;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationContext;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.util.ClassUtils;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;
import io.arconia.dev.ui.modules.boot.Origins;

/**
 * The page of the Spring Web MVC module that lists what turns an exception into a response: the
 * exception handler methods of the application and of its libraries, one row for each exception
 * a method handles, with the controllers it applies to.
 * <p>
 * A method declared in a controller handles the exceptions of that controller. A method
 * declared in a controller advice handles the exceptions of every controller, or of the
 * controllers the advice selects.
 */
final class ExceptionHandlersPage {

    static final String EVERY_CONTROLLER = "Every controller";

    static final String SOME_CONTROLLERS = "Some controllers";

    static final String ITS_CONTROLLER = "Its controller";

    private static final ReflectionUtils.MethodFilter EXCEPTION_HANDLER_METHODS = method -> AnnotatedElementUtils.hasAnnotation(method,
            ExceptionHandler.class);

    private final ApplicationContext applicationContext;

    ExceptionHandlersPage(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    TablePage page() {
        return TablePage.builder()
                .id("exception-handlers")
                .title("Exception handlers")
                .icon("shield-alert")
                .columns("Exception", "Handler", "Applies to", "Defined by")
                .filterColumn("Defined by")
                .rows(this::rows)
                .build();
    }

    int count() {
        return handlers().size();
    }

    private List<TableRow> rows() {
        Origins origins = new Origins(this.applicationContext);
        return handlers().stream()
                .map(handler -> TableRow.builder()
                        .id(handler.id())
                        .cells(handler.exceptionName(), handler.name(), appliesTo(handler.advice()), origins.of(handler.type().getName()))
                        .details(details(handler.type(), handler.method(), handler.exception(), handler.advice()))
                        .build())
                .toList();
    }

    /**
     * The exception handler methods of the application, one for each exception a method
     * handles, sorted by exception name and then by method name.
     */
    private List<Handler> handlers() {
        List<Handler> handlers = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        handlerTypes().forEach((type, advice) -> {
            for (Method method : MethodIntrospector.selectMethods(type, EXCEPTION_HANDLER_METHODS)) {
                for (Class<?> exception : exceptions(method)) {
                    Handler handler = new Handler(type, method, exception, advice);
                    if (ids.add(handler.id())) {
                        handlers.add(handler);
                    }
                }
            }
        });
        handlers.sort(Comparator.comparing(Handler::exceptionName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Handler::name, String.CASE_INSENSITIVE_ORDER));
        return handlers;
    }

    /**
     * A method that handles an exception, with the class that declares it and the controller
     * advice annotation of that class, if any.
     */
    private record Handler(Class<?> type, Method method, Class<?> exception, @Nullable ControllerAdvice advice) {

        String id() {
            return this.type.getName() + "#" + this.method.getName() + " " + this.exception.getName();
        }

        String exceptionName() {
            return ClassUtils.getShortName(this.exception);
        }

        String name() {
            return ClassUtils.getShortName(this.type) + "#" + this.method.getName();
        }

    }

    /**
     * The classes that can declare exception handler methods, as the application wrote them:
     * the controller advices, each with its annotation, and the controllers, without one.
     */
    private Map<Class<?>, @Nullable ControllerAdvice> handlerTypes() {
        Map<Class<?>, @Nullable ControllerAdvice> types = new LinkedHashMap<>();
        for (String name : this.applicationContext.getBeanNamesForAnnotation(ControllerAdvice.class)) {
            Class<?> type = userType(name);
            if (type != null) {
                types.put(type, AnnotatedElementUtils.findMergedAnnotation(type, ControllerAdvice.class));
            }
        }
        for (String name : this.applicationContext.getBeanNamesForAnnotation(Controller.class)) {
            Class<?> type = userType(name);
            if (type != null) {
                types.putIfAbsent(type, null);
            }
        }
        return types;
    }

    private @Nullable Class<?> userType(String beanName) {
        Class<?> type = this.applicationContext.getType(beanName, false);
        return (type != null) ? ClassUtils.getUserClass(type) : null;
    }

    /**
     * The exceptions a method handles: the ones its annotation names, or else the ones it takes
     * as arguments.
     */
    private static List<Class<?>> exceptions(Method method) {
        ExceptionHandler annotation = AnnotatedElementUtils.findMergedAnnotation(method, ExceptionHandler.class);
        if (annotation != null && annotation.value().length > 0) {
            return List.of(annotation.value());
        }
        return Arrays.stream(method.getParameterTypes()).filter(Throwable.class::isAssignableFrom).toList();
    }

    private static String appliesTo(@Nullable ControllerAdvice advice) {
        if (advice == null) {
            return ITS_CONTROLLER;
        }
        return selectors(advice).isEmpty() ? EVERY_CONTROLLER : SOME_CONTROLLERS;
    }

    /**
     * How a controller advice selects the controllers it applies to, if it selects any.
     */
    private static List<InfoItem> selectors(ControllerAdvice advice) {
        List<InfoItem> selectors = new ArrayList<>();
        List<String> packages = new ArrayList<>(List.of(advice.basePackages()));
        Arrays.stream(advice.basePackageClasses()).map(Class::getPackageName).forEach(packages::add);
        WebMvcSupport.addCode(selectors, "Controllers in", packages);
        WebMvcSupport.addCode(selectors, "Controllers of type", Arrays.stream(advice.assignableTypes()).map(Class::getName).toList());
        WebMvcSupport.addCode(selectors, "Controllers annotated with", Arrays.stream(advice.annotations()).map(Class::getName).toList());
        return selectors;
    }

    private static List<InfoItem> details(Class<?> type, Method method, Class<?> exception, @Nullable ControllerAdvice advice) {
        List<InfoItem> details = new ArrayList<>();
        details.add(InfoItem.code("Exception", exception.getName()));
        details.add(InfoItem.code("Handler method", type.getName() + "#" + method.getName()));
        ResponseStatus status = AnnotatedElementUtils.findMergedAnnotation(method, ResponseStatus.class);
        if (status != null) {
            HttpStatus code = status.code();
            details.add(InfoItem.builder().label("Response status").value(code.value() + " " + code.getReasonPhrase()).build());
        }
        ExceptionHandler annotation = AnnotatedElementUtils.findMergedAnnotation(method, ExceptionHandler.class);
        if (annotation != null && annotation.produces().length > 0) {
            details.add(InfoItem.code("Produces", List.of(annotation.produces())));
        }
        if (advice != null) {
            details.addAll(selectors(advice));
        }
        return details;
    }

}
