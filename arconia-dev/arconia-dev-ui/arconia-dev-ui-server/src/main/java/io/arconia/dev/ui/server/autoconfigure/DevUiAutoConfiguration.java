package io.arconia.dev.ui.server.autoconfigure;

import io.micrometer.observation.ObservationPredicate;
import jakarta.servlet.ServletContext;
import jakarta.servlet.http.HttpServletRequest;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.endpoint.SanitizingFunction;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionMessage;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.logging.LoggerGroups;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.web.server.Ssl;
import org.springframework.boot.web.server.autoconfigure.ServerProperties;
import org.springframework.boot.web.server.servlet.context.ServletWebServerInitializedEvent;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.http.server.observation.ServerRequestObservationContext;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.bootstrap.autoconfigure.ConditionalOnDevMode;
import io.arconia.dev.ui.api.DevUiModule;
import io.arconia.dev.ui.api.DevUiPage;
import io.arconia.dev.ui.api.TablePage;
import io.arconia.dev.ui.server.pages.DependenciesPage;
import io.arconia.dev.ui.server.pages.EnvironmentPage;
import io.arconia.dev.ui.server.pages.LoggersPage;
import io.arconia.dev.ui.server.pages.PropertiesPage;
import io.arconia.dev.ui.server.web.DevUiApplication;
import io.arconia.dev.ui.server.web.DevUiFilter;
import io.arconia.dev.ui.server.web.DevUiAccess;
import io.arconia.dev.ui.server.web.DevUiLogs;
import io.arconia.dev.ui.server.web.DevUiServlet;

/**
 * Auto-configuration for the Dev UI.
 */
@AutoConfiguration
@ConditionalOnDevMode
@ConditionalOnWebApplication(type = Type.SERVLET)
@ConditionalOnBooleanProperty(prefix = DevUiProperties.CONFIG_PREFIX, name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(DevUiProperties.class)
@Incubating
public final class DevUiAutoConfiguration {

    private static final Logger logger = LoggerFactory.getLogger(DevUiAutoConfiguration.class);

    private static final String URL_MAPPING = DevUiServlet.BASE_PATH + "/*";

    /**
     * The Dev UI has its own servlet and doesn't use the Spring MVC setup of the application.
     * That way, the application's Spring MVC configuration (servlet path, interceptors,
     * message converters, error handling) doesn't affect the Dev UI, and the Dev UI adds
     * nothing to it.
     * <p>
     * The servlet is initialized when the application starts. Requests reach it through the
     * Dev UI filter, not through the web server, which would otherwise initialize it on the
     * first request.
     * <p>
     * The pages and the modules are looked up when the servlet is initialized, not here.
     * Spring Boot creates this bean while it creates the web server, before the other beans.
     * Looking them up here would create everything they depend on, such as a data source,
     * too early.
     */
    @Bean
    ServletRegistrationBean<DevUiServlet> devUiServlet(ObjectProvider<DevUiPage> pages, ObjectProvider<DevUiModule> modules, DevUiLogs devUiLogs,
            ApplicationContext applicationContext
    ) {
        ServletRegistrationBean<DevUiServlet> registration = new ServletRegistrationBean<>(
                new DevUiServlet(() -> pages.stream().toList(), () -> modules.stream().toList(), devUiLogs, new DevUiApplication(applicationContext)),
                URL_MAPPING);
        registration.setName("arconiaDevUiServlet");
        registration.setLoadOnStartup(1);
        return registration;
    }

    @Bean
    TablePage devUiPropertiesPage(ConfigurableEnvironment environment, ApplicationContext applicationContext,
            ObjectProvider<SanitizingFunction> sanitizingFunctions
    ) {
        return PropertiesPage.create(environment, applicationContext.getClassLoader(), sanitizingFunctions.orderedStream().toList());
    }

    @Bean
    TablePage devUiEnvironmentPage(ConfigurableEnvironment environment, ObjectProvider<SanitizingFunction> sanitizingFunctions) {
        return EnvironmentPage.create(environment, sanitizingFunctions.orderedStream().toList());
    }

    @Bean
    @ConditionalOnBean(LoggingSystem.class)
    TablePage devUiLoggersPage(LoggingSystem loggingSystem, ObjectProvider<LoggerGroups> loggerGroups) {
        return LoggersPage.create(loggingSystem, loggerGroups.getIfAvailable(LoggerGroups::new));
    }

    @Bean
    @Conditional(OnSbomCondition.class)
    TablePage devUiDependenciesPage(ResourceLoader resourceLoader) {
        Resource sbom = DependenciesPage.findSbom(resourceLoader);
        Assert.state(sbom != null, "The SBOM of the application was not found");
        return DependenciesPage.create(sbom);
    }

    @Bean
    DevUiAccess devUiAccess() {
        return new DevUiAccess();
    }

    @Bean
    DevUiLogs devUiLogs() {
        return new DevUiLogs();
    }

    /**
     * The filter runs before the other filters of the application, including Spring Security,
     * and passes the requests it accepts straight to the servlet, so that none of those
     * filters gets in the way of the Dev UI.
     */
    @Bean
    FilterRegistrationBean<DevUiFilter> devUiFilter(ServletRegistrationBean<DevUiServlet> devUiServlet, DevUiAccess devUiAccess) {
        DevUiServlet servlet = devUiServlet.getServlet();
        Assert.notNull(servlet, "servlet cannot be null");
        FilterRegistrationBean<DevUiFilter> registration = new FilterRegistrationBean<>(new DevUiFilter(servlet, devUiAccess));
        registration.setName("arconiaDevUiFilter");
        // The pattern also matches the path of the Dev UI itself, without a trailing slash.
        registration.addUrlPatterns(URL_MAPPING);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }

    /**
     * Logs the address of the Dev UI when the application has started, so that the developer
     * can open it from the log. The web server reports its port once it is ready, which also
     * covers a port chosen at random. The management server reports its own port the same
     * way when it runs separately, and it has no Dev UI.
     * <p>
     * An application deployed to a web server of its own doesn't start one, and may not have
     * these classes. It then has no address to log.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(ServletWebServerInitializedEvent.class)
    static class AddressLogConfiguration {

        @Bean
        ApplicationListener<ServletWebServerInitializedEvent> devUiAddressLogger(ApplicationContext applicationContext,
                ObjectProvider<ServerProperties> serverProperties
        ) {
            return event -> {
                if (event.getApplicationContext() != applicationContext) {
                    return;
                }
                ServerProperties properties = serverProperties.getIfAvailable();
                ServletContext servletContext = event.getApplicationContext().getServletContext();
                logger.info("The Arconia Dev UI is available at {}", address(properties != null && Ssl.isEnabled(properties.getSsl()),
                        event.getWebServer().getPort(), (servletContext != null) ? servletContext.getContextPath() : ""));
            };
        }

    }

    /**
     * The address of the Dev UI on the local machine, the only one it accepts requests from.
     */
    static String address(boolean secure, int port, String contextPath) {
        return "%s://localhost:%d%s%s".formatted(secure ? "https" : "http", port, contextPath, DevUiServlet.BASE_PATH);
    }

    @Bean
    @ConditionalOnBooleanProperty(prefix = DevUiProperties.CONFIG_PREFIX, name = "observations.enabled", havingValue = false, matchIfMissing = true)
    ObservationPredicate devUiObservationPredicate() {
        return (name, context) -> !(context instanceof ServerRequestObservationContext serverContext
                && isDevUiRequest(serverContext.getCarrier()));
    }

    /**
     * Matches when the application has an SBOM at one of the locations Spring Boot looks at.
     */
    static final class OnSbomCondition extends SpringBootCondition {

        @Override
        public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
            ConditionMessage.Builder message = ConditionMessage.forCondition("SBOM");
            Resource sbom = DependenciesPage.findSbom(context.getResourceLoader());
            return (sbom != null) ? ConditionOutcome.match(message.found("SBOM").items(sbom))
                    : ConditionOutcome.noMatch(message.didNotFind("an SBOM at").items(DependenciesPage.LOCATIONS));
        }

    }

    private static boolean isDevUiRequest(@Nullable HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (!uri.startsWith(contextPath)) {
            return false;
        }
        String path = uri.substring(contextPath.length());
        return path.equals(DevUiServlet.BASE_PATH) || path.startsWith(DevUiServlet.BASE_PATH + "/");
    }

}
