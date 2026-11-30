package io.arconia.dev.ui.modules.webmvc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.ClassUtils;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import io.arconia.dev.ui.api.InfoItem;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.api.TableRow;

/**
 * The page of the Spring Web MVC module that lists what the application allows pages from other
 * origins to request: its cross-origin rules, each with the paths it applies to, the origins
 * and methods it allows, and where it is declared.
 * <p>
 * The rules are the ones registered for the controllers of the application, with a {@code
 * WebMvcConfigurer} or as a bean, and the ones declared with {@code @CrossOrigin} on a
 * controller or one of its methods. Spring doesn't expose the latter, so they are read from the
 * annotations, with the defaults Spring gives them.
 */
final class CorsPage {

    static final String CORS_MAPPINGS = "CORS mappings";

    private final ApplicationContext applicationContext;

    CorsPage(ApplicationContext applicationContext) {
        this.applicationContext = applicationContext;
    }

    TablePage page() {
        return TablePage.builder()
                .id("cors")
                .title("CORS")
                .icon("shield-check")
                .columns("Path", "Allowed origins", "Allowed methods", "Declared by")
                .rows(this::rows)
                .build();
    }

    int count() {
        return rules().size();
    }

    private List<TableRow> rows() {
        Set<String> ids = new HashSet<>();
        return rules().stream().map(rule -> row(ids, rule.path(), rule.configuration(), rule.declaredBy(), rule.handler())).toList();
    }

    /**
     * The rules of the application, sorted by path and then by where they are declared.
     */
    private List<Rule> rules() {
        List<Rule> rules = new ArrayList<>();
        RequestMappingHandlerMapping mapping = WebMvcSupport.requestMapping(this.applicationContext);
        Set<UrlBasedCorsConfigurationSource> seen = new HashSet<>();
        if (mapping != null && mapping.getCorsConfigurationSource() instanceof UrlBasedCorsConfigurationSource source) {
            seen.add(source);
            source.getCorsConfigurations().forEach((path, configuration) -> rules.add(new Rule(path, configuration, CORS_MAPPINGS, null)));
        }
        // A source defined as a bean belongs to a filter, as with Spring Security.
        this.applicationContext.getBeansOfType(UrlBasedCorsConfigurationSource.class, false, false).forEach((name, source) -> {
            if (seen.add(source)) {
                source.getCorsConfigurations().forEach((path, configuration) -> rules.add(new Rule(path, configuration, "Bean " + name, null)));
            }
        });
        if (mapping != null) {
            mapping.getHandlerMethods().forEach((info, handler) -> {
                CorsConfiguration configuration = declared(handler,
                        info.getMethodsCondition().getMethods().stream().map(RequestMethod::name).sorted().toList());
                if (configuration != null) {
                    String declaredBy = "@CrossOrigin on " + ClassUtils.getShortName(handler.getBeanType()) + "#" + handler.getMethod().getName();
                    for (String path : new TreeSet<>(info.getPatternValues())) {
                        rules.add(new Rule(path, configuration, declaredBy, handler.getBeanType().getName() + "#" + handler.getMethod().getName()));
                    }
                }
            });
        }
        rules.sort(Comparator.comparing(Rule::path, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Rule::declaredBy, String.CASE_INSENSITIVE_ORDER));
        return rules;
    }

    /**
     * What a path allows pages from other origins to request, with where that is declared and,
     * for a rule declared on a handler method, the method.
     */
    private record Rule(String path, CorsConfiguration configuration, String declaredBy, @Nullable String handler) {
    }

    /**
     * The rule a handler method declares with the annotation, on its class, on itself, or on
     * both. In the last case the two are combined and the method takes precedence. What the
     * annotations leave out falls back to Spring's defaults, and the methods are those of the
     * mapping when it names some.
     */
    private @Nullable CorsConfiguration declared(HandlerMethod handler, List<String> mappingMethods) {
        CrossOrigin onType = AnnotatedElementUtils.findMergedAnnotation(handler.getBeanType(), CrossOrigin.class);
        CrossOrigin onMethod = AnnotatedElementUtils.findMergedAnnotation(handler.getMethod(), CrossOrigin.class);
        if (onType == null && onMethod == null) {
            return null;
        }
        CorsConfiguration configuration = new CorsConfiguration();
        for (CrossOrigin annotation : Arrays.asList(onType, onMethod)) {
            if (annotation == null) {
                continue;
            }
            Arrays.stream(annotation.origins()).map(this::resolve).forEach(configuration::addAllowedOrigin);
            Arrays.stream(annotation.originPatterns()).map(this::resolve).forEach(configuration::addAllowedOriginPattern);
            Arrays.stream(annotation.methods()).map(RequestMethod::name).forEach(configuration::addAllowedMethod);
            Arrays.stream(annotation.allowedHeaders()).map(this::resolve).forEach(configuration::addAllowedHeader);
            Arrays.stream(annotation.exposedHeaders()).map(this::resolve).forEach(configuration::addExposedHeader);
            String allowCredentials = resolve(annotation.allowCredentials());
            if (StringUtils.hasText(allowCredentials)) {
                configuration.setAllowCredentials(Boolean.parseBoolean(allowCredentials));
            }
            if (annotation.maxAge() >= 0) {
                configuration.setMaxAge(annotation.maxAge());
            }
        }
        if (CollectionUtils.isEmpty(configuration.getAllowedMethods())) {
            mappingMethods.forEach(configuration::addAllowedMethod);
        }
        return configuration.applyPermitDefaultValues();
    }

    private String resolve(String value) {
        return this.applicationContext.getEnvironment().resolvePlaceholders(value);
    }

    private static TableRow row(Set<String> ids, String path, CorsConfiguration configuration, String declaredBy, @Nullable String handler) {
        List<String> origins = new ArrayList<>();
        origins.addAll(orEmpty(configuration.getAllowedOrigins()));
        origins.addAll(orEmpty(configuration.getAllowedOriginPatterns()));
        List<InfoItem> details = new ArrayList<>();
        WebMvcSupport.addCode(details, "Allowed headers", orEmpty(configuration.getAllowedHeaders()));
        WebMvcSupport.addCode(details, "Exposed headers", orEmpty(configuration.getExposedHeaders()));
        details.add(InfoItem.of("Credentials", Boolean.TRUE.equals(configuration.getAllowCredentials()) ? "Allowed" : "Not allowed"));
        if (configuration.getMaxAge() != null) {
            details.add(InfoItem.of("Max age", configuration.getMaxAge() + " seconds"));
        }
        if (handler != null) {
            details.add(InfoItem.code("Handler method", handler));
        }
        return TableRow.builder()
                .id(WebMvcSupport.uniqueId(ids, path + " " + declaredBy))
                .cells(path, String.join(", ", origins), String.join(", ", orEmpty(configuration.getAllowedMethods())), declaredBy)
                .details(details)
                .build();
    }

    private static List<String> orEmpty(@Nullable List<String> values) {
        return (values != null) ? values : List.of();
    }

}
