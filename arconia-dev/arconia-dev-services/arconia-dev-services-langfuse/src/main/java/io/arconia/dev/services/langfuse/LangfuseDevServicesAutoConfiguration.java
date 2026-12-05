package io.arconia.dev.services.langfuse;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;
import org.testcontainers.utility.DockerImageName;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServiceCategories;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.langfuse.LangfuseDevServicesAutoConfiguration.LangfuseDevServicesRegistrar;
import io.arconia.dev.services.langfuse.LangfuseDevServicesAutoConfiguration.LangfuseExportersRegistrar;
import io.arconia.opentelemetry.autoconfigure.exporter.OpenTelemetryExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.OpenTelemetryLoggingExporterProperties;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.OpenTelemetryMetricsExporterProperties;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.ConditionalOnOpenTelemetryTracingExporter;
import io.arconia.testcontainers.langfuse.LangfuseContainer;

/**
 * Auto-configuration for Langfuse Dev Services.
 */
@AutoConfiguration(before = { OpenTelemetryExporterAutoConfiguration.class, ServiceConnectionAutoConfiguration.class })
@ConditionalOnDevServicesEnabled("langfuse")
@EnableConfigurationProperties(LangfuseDevServicesProperties.class)
@Import(LangfuseExportersRegistrar.class)
public final class LangfuseDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "langfuse";

    static final String COMPATIBLE_IMAGE_NAME = "langfuse/langfuse";

    static final String PUBLIC_KEY_ENVIRONMENT_VARIABLE = "LANGFUSE_INIT_PROJECT_PUBLIC_KEY";

    static final String SECRET_KEY_ENVIRONMENT_VARIABLE = "LANGFUSE_INIT_PROJECT_SECRET_KEY";

    static LangfuseContainer createContainer(LangfuseDevServicesProperties properties) {
        LangfuseContainer container = new LangfuseContainer(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME));
        // Unless set, the worker image follows the Langfuse image, so that both run the same version.
        String workerImageName = properties.getWorkerImageName();
        if (StringUtils.hasText(workerImageName)) {
            container.withWorkerImage(workerImageName);
        }
        // Langfuse redirects to this URL, such as after signing out, so it must use the port on the host,
        // which is only known in advance when it's fixed. A value set via the environment takes precedence.
        if (properties.getPort() != 0) {
            container.withEnv("NEXTAUTH_URL", "http://localhost:" + properties.getPort());
        }
        return container
                .withPostgresImage(properties.getPostgresImageName())
                .withClickHouseImage(properties.getClickhouseImageName())
                .withRedisImage(properties.getRedisImageName())
                .withFlociImage(properties.getFlociImageName())
                .withEnv(PUBLIC_KEY_ENVIRONMENT_VARIABLE, properties.getPublicKey())
                .withEnv(SECRET_KEY_ENVIRONMENT_VARIABLE, properties.getSecretKey());
    }

    static class LangfuseDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(LangfuseDevServicesProperties.CONFIG_PREFIX, LangfuseDevServicesProperties.class);

            registry.registerDevService(service -> service
                    .name(SERVICE_NAME)
                    .title("Langfuse")
                    .description("Open-source LLM engineering platform for tracing, evaluating, and debugging AI applications.")
                    .icon("messages-square")
                    .category(DevServiceCategories.OPENTELEMETRY)
                    .properties(properties)
                    .container(LangfuseContainer.class, () -> createContainer(properties))
                    .port(LangfuseContainer.HTTP_PORT)
                    .link("Langfuse UI", LangfuseContainer.HTTP_PORT));
        }

    }

    /**
     * Langfuse accepts traces only, so logs and metrics are not exported while the dev service
     * is enabled, whether or not its container is started.
     */
    static class LangfuseExportersRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            addDynamicProperty(OpenTelemetryLoggingExporterProperties.CONFIG_PREFIX + ".type", () -> "none");
            addDynamicProperty(OpenTelemetryMetricsExporterProperties.CONFIG_PREFIX + ".type", () -> "none");
        }

    }

    /**
     * The dev service is only started when the application exports traces via OTLP, since it
     * would receive nothing otherwise.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnOpenTelemetryTracingExporter("otlp")
    @Import(LangfuseDevServicesRegistrar.class)
    static class LangfuseDevServiceConfiguration {}

}
