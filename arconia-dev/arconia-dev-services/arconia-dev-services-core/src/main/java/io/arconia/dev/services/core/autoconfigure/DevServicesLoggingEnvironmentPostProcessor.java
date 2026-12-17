package io.arconia.dev.services.core.autoconfigure;

import java.util.Map;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.DefaultPropertiesPropertySource;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

import io.arconia.core.bootstrap.BootstrapMode;

/**
 * Turns down the logs Testcontainers writes about its own progress in dev mode, such as
 * connecting to the container runtime and its image pull policy. Each dev service already
 * logs a line when it's ready, with what the developer needs. The lines about each container,
 * written by the {@code tc} loggers, stay, since they're the only sign of progress while an
 * image is pulled.
 * <p>
 * The level is a default property: it only applies when the dev services are enabled and the
 * application doesn't set {@value #LOGGER_PROPERTY} itself. It runs after the application
 * configuration is loaded, so that it can tell, and before Spring Boot applies the logging levels.
 */
class DevServicesLoggingEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String LOGGER_PROPERTY = "logging.level.org.testcontainers";

    static final String LEVEL = "WARN";

    private static final String ENABLED_PROPERTY = GlobalDevServicesProperties.CONFIG_PREFIX + ".enabled";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (BootstrapMode.detect() != BootstrapMode.DEV) {
            return;
        }
        Binder binder = Binder.get(environment);
        if (!binder.bind(ENABLED_PROPERTY, Boolean.class).orElse(true)) {
            return;
        }
        if (binder.bind(LOGGER_PROPERTY, String.class).isBound()) {
            return;
        }
        DefaultPropertiesPropertySource.addOrMerge(Map.of(LOGGER_PROPERTY, LEVEL), environment.getPropertySources());
    }

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER + 1;
    }

}
