package io.arconia.dev.services.lgtm;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.ResourcePatternUtils;
import org.springframework.util.Assert;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.grafana.LgtmStackContainer;
import org.testcontainers.images.builder.Transferable;

/**
 * Grafana dashboards provisioned in the Grafana LGTM Dev Service: the built-in dashboards
 * matching the application, and the ones contributed by the classpath under
 * {@value #CONTRIBUTED_LOCATION}. They replace the dashboards bundled with the container image.
 */
final class LgtmDashboards {

    private static final Logger logger = LoggerFactory.getLogger(LgtmDashboards.class);

    /**
     * Classpath location where applications and libraries contribute Grafana dashboards.
     */
    static final String CONTRIBUTED_LOCATION = "META-INF/grafana/dashboards";

    static final String CONTRIBUTED_LOCATION_PATTERN = "classpath*:" + CONTRIBUTED_LOCATION + "/*.json";

    static final String BUILT_IN_LOCATION = "io/arconia/dev/services/lgtm/dashboards";

    /**
     * Directory inside the container where all the dashboards are copied.
     */
    static final String CONTAINER_DASHBOARDS_PATH = "/otel-lgtm/dashboards";

    /**
     * How often Grafana looks for dashboards added to {@value #CONTAINER_DASHBOARDS_PATH} while it
     * runs, as when another application connects to the Dev Service and adds its own. Grafana's
     * default is much longer.
     */
    static final int UPDATE_INTERVAL_SECONDS = 5;

    /**
     * Dashboard provider configuration of the container image, replaced with the Arconia one
     * so that only the Arconia dashboards are provisioned.
     */
    static final String PROVIDER_FILE_PATH = "/otel-lgtm/grafana/conf/provisioning/dashboards/grafana-dashboards.yaml";

    static final String PROVIDER_CONFIG = """
            apiVersion: 1

            providers:
              - name: Arconia
                type: file
                updateIntervalSeconds: %d
                options:
                  path: %s
                  foldersFromFilesStructure: false
            """.formatted(UPDATE_INTERVAL_SECONDS, CONTAINER_DASHBOARDS_PATH);

    /**
     * Resources extracted from a jar carry no usable permissions, so an explicit mode
     * makes the files readable by the Grafana process.
     */
    private static final int FILE_MODE = 0644;


    private static final String CONVENTIONS_PROPERTY = "management.observations.conventions";

    private static final String OPENTELEMETRY_HTTP_CONVENTIONS_CLASS = "io.arconia.observation.opentelemetry.autoconfigure.HttpConventionsAutoConfiguration";

    private static final String SPRING_MVC_CLASS = "org.springframework.web.servlet.DispatcherServlet";

    private static final String SPRING_WEBFLUX_CLASS = "org.springframework.web.reactive.DispatcherHandler";

    private static final String REST_CLIENT_OBSERVATION_CLASS = "org.springframework.boot.restclient.observation.ObservationRestClientCustomizer";

    private static final String WEB_CLIENT_OBSERVATION_CLASS = "org.springframework.boot.webclient.observation.ObservationWebClientCustomizer";

    private static final String OPENTELEMETRY_GRPC_CONVENTIONS_CLASS = "io.arconia.observation.opentelemetry.autoconfigure.GrpcConventionsAutoConfiguration";

    private static final String GRPC_SERVER_OBSERVATION_CLASS = "org.springframework.boot.grpc.server.autoconfigure.GrpcServerObservationAutoConfiguration";

    private static final String GRPC_CLIENT_OBSERVATION_CLASS = "org.springframework.boot.grpc.client.autoconfigure.GrpcClientObservationAutoConfiguration";

    private static final String OPENTELEMETRY_AI_CONVENTIONS_CLASS = "io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsAutoConfiguration";

    private static final String OPENTELEMETRY_AI_CONVENTIONS_PROPERTY = "arconia.observations.conventions.opentelemetry.ai.enabled";

    private static final String LOGBACK_CLASS = "ch.qos.logback.classic.LoggerContext";

    /**
     * File name of the built-in dashboard opened as the Grafana home page, unless the
     * application sets its own: it lists the provisioned dashboards and links to the tools for
     * exploring the telemetry.
     */
    static final String DEFAULT_HOME = "home.json";

    static final List<BuiltInDashboard> BUILT_IN = List.of(
            new BuiltInDashboard(DEFAULT_HOME, (environment, classLoader) -> true),
            new BuiltInDashboard("jvm-micrometer.json", openTelemetryConventions().negate()),
            new BuiltInDashboard("jvm-opentelemetry.json", openTelemetryConventions()),
            new BuiltInDashboard("http-server-micrometer.json", openTelemetryConventions().negate().and(httpServer())),
            new BuiltInDashboard("http-server-opentelemetry.json", openTelemetryConventions().and(httpServer())),
            new BuiltInDashboard("http-client-micrometer.json",
                    openTelemetryHttpClientConventions().negate().and(classPresent(REST_CLIENT_OBSERVATION_CLASS).or(classPresent(WEB_CLIENT_OBSERVATION_CLASS)))),
            new BuiltInDashboard("http-client-opentelemetry.json", openTelemetryHttpClientConventions()),
            new BuiltInDashboard("grpc-server-micrometer.json",
                    openTelemetryGrpcConventions().negate().and(classPresent(GRPC_SERVER_OBSERVATION_CLASS))),
            new BuiltInDashboard("grpc-server-opentelemetry.json", openTelemetryGrpcConventions().and(classPresent(GRPC_SERVER_OBSERVATION_CLASS))),
            new BuiltInDashboard("grpc-client-micrometer.json",
                    openTelemetryGrpcConventions().negate().and(classPresent(GRPC_CLIENT_OBSERVATION_CLASS))),
            new BuiltInDashboard("grpc-client-opentelemetry.json", openTelemetryGrpcConventions().and(classPresent(GRPC_CLIENT_OBSERVATION_CLASS))),
            new BuiltInDashboard("logging.json", classPresent(LOGBACK_CLASS)),
            new BuiltInDashboard("genai-opentelemetry.json", openTelemetryAiConventions()));

    /**
     * Grafana environment variable pointing at the dashboard to open as the home page.
     */
    static final String HOME_DASHBOARD_ENV = "GF_DASHBOARDS_DEFAULT_HOME_DASHBOARD_PATH";

    private final boolean enabled;

    private final Map<String, Resource> dashboards;

    @Nullable
    private final String home;

    private LgtmDashboards(boolean enabled, Map<String, Resource> dashboards, @Nullable String home) {
        this.enabled = enabled;
        this.dashboards = Collections.unmodifiableMap(dashboards);
        this.home = home;
    }

    /**
     * Collect the dashboards to provision for the application: the built-in dashboards whose
     * condition holds, unless turned off, then the contributed ones. When two dashboards share
     * a file name, the first one wins and the other is ignored with a warning. The home dashboard,
     * if configured and not empty, must be one of the collected dashboards. Otherwise, the built-in
     * home dashboard is the home page, unless the built-in dashboards are turned off. When provisioning is disabled,
     * nothing is collected and the container is left as the image ships it.
     */
    static LgtmDashboards collect(Environment environment, ResourceLoader resourceLoader, LgtmDevServicesProperties.Dashboards options) {
        Assert.notNull(environment, "environment cannot be null");
        Assert.notNull(resourceLoader, "resourceLoader cannot be null");
        Assert.notNull(options, "options cannot be null");

        if (!options.isEnabled()) {
            logger.debug("Grafana dashboards provisioning is disabled");
            return new LgtmDashboards(false, Map.of(), null);
        }

        Map<String, Resource> dashboards = new LinkedHashMap<>();
        ClassLoader classLoader = resourceLoader.getClassLoader();
        if (options.getBuiltIn().isEnabled()) {
            for (BuiltInDashboard dashboard : BUILT_IN) {
                if (dashboard.condition().test(environment, classLoader)) {
                    dashboards.put(dashboard.fileName(),
                            new ClassPathResource(BUILT_IN_LOCATION + "/" + dashboard.fileName(), LgtmDashboards.class.getClassLoader()));
                }
            }
        }
        for (Resource resource : contributedDashboards(resourceLoader)) {
            String fileName = resource.getFilename();
            Assert.notNull(fileName, "fileName cannot be null");
            Resource existing = dashboards.putIfAbsent(fileName, resource);
            if (existing != null) {
                logger.warn("Ignoring Grafana dashboard '{}' from {} because another one with the same file name is provisioned from {}",
                        fileName, resource, existing);
            }
        }
        String home = StringUtils.hasText(options.getHome()) ? options.getHome()
                : (options.getBuiltIn().isEnabled() ? DEFAULT_HOME : null);
        if (home != null) {
            Assert.state(dashboards.containsKey(home),
                    () -> "Grafana home dashboard '%s' is not among the provisioned dashboards: %s".formatted(home, dashboards.keySet()));
        }
        logger.debug("Grafana dashboards to provision: {}", dashboards.keySet());
        return new LgtmDashboards(true, dashboards, home);
    }

    private static List<Resource> contributedDashboards(ResourceLoader resourceLoader) {
        try {
            return List.of(ResourcePatternUtils.getResourcePatternResolver(resourceLoader).getResources(CONTRIBUTED_LOCATION_PATTERN));
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to scan the classpath for Grafana dashboards in " + CONTRIBUTED_LOCATION, ex);
        }
    }

    /**
     * Whether dashboards are provisioned at all.
     */
    boolean enabled() {
        return enabled;
    }

    /**
     * The dashboards to provision, by file name.
     */
    Map<String, Resource> dashboards() {
        return dashboards;
    }

    /**
     * File name of the dashboard to open as the Grafana home page, if any.
     */
    @Nullable
    String home() {
        return home;
    }

    /**
     * Copy the provider configuration and the dashboards into the container, replacing the
     * dashboards bundled with the image, and point Grafana at the home dashboard, if any.
     * Does nothing when provisioning is disabled.
     */
    void applyTo(LgtmStackContainer container) {
        Assert.notNull(container, "container cannot be null");
        if (!enabled) {
            return;
        }
        container.withCopyToContainer(Transferable.of(PROVIDER_CONFIG.getBytes(StandardCharsets.UTF_8), FILE_MODE), PROVIDER_FILE_PATH);
        dashboards.forEach((fileName, resource) -> container.withCopyToContainer(
                Transferable.of(readContent(resource), FILE_MODE), CONTAINER_DASHBOARDS_PATH + "/" + fileName));
        if (home != null) {
            container.withEnv(HOME_DASHBOARD_ENV, CONTAINER_DASHBOARDS_PATH + "/" + home);
        }
    }

    /**
     * Add the dashboards a running container doesn't have yet, as when the application connects
     * to a Grafana LGTM Dev Service started by another application. A dashboard with the same
     * file name as one in the container is left as it is, so the dashboards of the application that
     * started the container stay as they are. Grafana picks up the added dashboards within
     * {@value #UPDATE_INTERVAL_SECONDS} seconds. The home dashboard is set when the container is
     * created, so it isn't changed. Nothing is added when the container doesn't provision
     * the Arconia dashboards, as when its application turned provisioning off.
     */
    void addMissingTo(ContainerState container) throws IOException, InterruptedException {
        Assert.notNull(container, "container cannot be null");
        if (!enabled || dashboards.isEmpty()) {
            return;
        }
        ExecResult provider = container.execInContainer("cat", PROVIDER_FILE_PATH);
        ExecResult listing = container.execInContainer("ls", "-1", CONTAINER_DASHBOARDS_PATH);
        if (provider.getExitCode() != 0 || !provider.getStdout().contains(CONTAINER_DASHBOARDS_PATH) || listing.getExitCode() != 0) {
            logger.info("The dashboards of this application aren't added to the Grafana LGTM Dev Service started by another "
                    + "application, since it doesn't provision dashboards");
            return;
        }
        Set<String> existing = Set.of(listing.getStdout().strip().split("\\R"));
        List<String> added = new ArrayList<>();
        for (Map.Entry<String, Resource> dashboard : dashboards.entrySet()) {
            String fileName = dashboard.getKey();
            if (existing.contains(fileName)) {
                logger.debug("Grafana dashboard '{}' is already provisioned in the Grafana LGTM Dev Service", fileName);
                continue;
            }
            container.copyFileToContainer(Transferable.of(readContent(dashboard.getValue()), FILE_MODE),
                    CONTAINER_DASHBOARDS_PATH + "/" + fileName);
            added.add(fileName);
        }
        if (!added.isEmpty()) {
            logger.info("Added Grafana dashboards {} to the Grafana LGTM Dev Service started by another application", added);
        }
    }

    private static byte[] readContent(Resource resource) {
        try {
            return resource.getContentAsByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read Grafana dashboard " + resource, ex);
        }
    }

    /**
     * Whether the Spring Boot property selects the OpenTelemetry conventions, compared the way
     * Spring Boot does, ignoring case and separators. Spring Boot applies them to the JVM metrics
     * and to the HTTP server requests of both Spring MVC and Spring WebFlux.
     */
    private static BiPredicate<Environment, @Nullable ClassLoader> openTelemetryConventions() {
        return (environment, classLoader) -> {
            String conventions = environment.getProperty(CONVENTIONS_PROPERTY, "micrometer");
            return "opentelemetry".equals(conventions.replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT));
        };
    }

    private static BiPredicate<Environment, @Nullable ClassLoader> httpServer() {
        return classPresent(SPRING_MVC_CLASS).or(classPresent(SPRING_WEBFLUX_CLASS));
    }

    /**
     * The OpenTelemetry HTTP client conventions come from the Arconia module and apply to
     * {@code RestClient} and {@code RestTemplate} only: {@code WebClient} keeps the Micrometer ones.
     */
    private static BiPredicate<Environment, @Nullable ClassLoader> openTelemetryHttpClientConventions() {
        return openTelemetryConventions()
                .and(classPresent(OPENTELEMETRY_HTTP_CONVENTIONS_CLASS))
                .and(classPresent(REST_CLIENT_OBSERVATION_CLASS));
    }

    /**
     * The OpenTelemetry gRPC conventions come from the Arconia module: Spring Boot applies none to gRPC calls.
     */
    private static BiPredicate<Environment, @Nullable ClassLoader> openTelemetryGrpcConventions() {
        return openTelemetryConventions().and(classPresent(OPENTELEMETRY_GRPC_CONVENTIONS_CLASS));
    }

    private static BiPredicate<Environment, @Nullable ClassLoader> openTelemetryAiConventions() {
        return classPresent(OPENTELEMETRY_AI_CONVENTIONS_CLASS).and(propertyEnabled(OPENTELEMETRY_AI_CONVENTIONS_PROPERTY));
    }

    private static BiPredicate<Environment, @Nullable ClassLoader> classPresent(String className) {
        return (environment, classLoader) -> ClassUtils.isPresent(className, classLoader);
    }

    private static BiPredicate<Environment, @Nullable ClassLoader> propertyEnabled(String name) {
        return (environment, classLoader) -> environment.getProperty(name, Boolean.class, true);
    }

    /**
     * A dashboard shipped with the Dev Service, provisioned when its condition holds
     * for the application environment and class loader.
     */
    record BuiltInDashboard(String fileName, BiPredicate<Environment, @Nullable ClassLoader> condition) {}

}
