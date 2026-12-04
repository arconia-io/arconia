package io.arconia.dev.services.phoenix;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServiceCategories;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.core.ssl.SslBundleFiles;
import io.arconia.dev.services.phoenix.PhoenixDevServicesAutoConfiguration.PhoenixDevServicesRegistrar;
import io.arconia.dev.services.phoenix.PhoenixDevServicesAutoConfiguration.PhoenixExportersRegistrar;
import io.arconia.opentelemetry.autoconfigure.exporter.OpenTelemetryExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.OpenTelemetryLoggingExporterProperties;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.OpenTelemetryMetricsExporterProperties;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.ConditionalOnOpenTelemetryTracingExporter;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp.OtlpTracingConnectionDetails;
import io.arconia.testcontainers.phoenix.PhoenixContainer;

/**
 * Auto-configuration for Arize Phoenix Dev Services.
 */
@AutoConfiguration(before = { OpenTelemetryExporterAutoConfiguration.class, ServiceConnectionAutoConfiguration.class })
@ConditionalOnDevServicesEnabled("phoenix")
@EnableConfigurationProperties(PhoenixDevServicesProperties.class)
@Import(PhoenixExportersRegistrar.class)
public final class PhoenixDevServicesAutoConfiguration {

    static final String COMPATIBLE_IMAGE_NAME = "arizephoenix/phoenix";

    /**
     * Where the SSL files are copied in the container.
     */
    static final String SSL_DIRECTORY = "/arconia/ssl/";

    static PhoenixContainer createContainer(PhoenixDevServicesProperties properties) {
        return new PhoenixContainer(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME));
    }

    /**
     * Configure Phoenix to serve both its HTTP port, including the UI, and its gRPC port over SSL,
     * with the certificate and key of the bundle. The readiness check then uses SSL too,
     * trusting any certificate since the dev service presents its own.
     */
    static void configureSsl(PhoenixContainer container, SslBundle bundle) {
        container.withCopyToContainer(SslBundleFiles.certificateChain(bundle), SSL_DIRECTORY + "server.crt");
        container.withCopyToContainer(SslBundleFiles.privateKey(bundle), SSL_DIRECTORY + "server.key");
        container.withEnv("PHOENIX_TLS_ENABLED", "true");
        container.withEnv("PHOENIX_TLS_CERT_FILE", SSL_DIRECTORY + "server.crt");
        container.withEnv("PHOENIX_TLS_KEY_FILE", SSL_DIRECTORY + "server.key");
        container.waitingFor(Wait.forHttp("/readyz").forPort(PhoenixContainer.HTTP_PORT).usingTls().allowInsecure().forStatusCode(200));
    }

    static class PhoenixDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(PhoenixDevServicesProperties.CONFIG_PREFIX, PhoenixDevServicesProperties.class);

            registry.registerDevService(service -> service
                    .name("phoenix")
                    .title("Phoenix")
                    .description("AI observability platform for experimenting with, evaluating, and troubleshooting AI applications.")
                    .icon("flame")
                    .category(DevServiceCategories.OPENTELEMETRY)
                    .properties(properties)
                    .container(PhoenixContainer.class, () -> createContainer(properties))
                    .port(PhoenixContainer.HTTP_PORT)
                    .additionalPort(PhoenixContainer.OTLP_GRPC_PORT, properties.getOtlpGrpcPort())
                    .ssl(PhoenixDevServicesAutoConfiguration::configureSsl)
                    .discovery(OtlpTracingConnectionDetails.class, PhoenixDiscoveredConnectionDetails::new)
                    .link("Phoenix UI", PhoenixContainer.HTTP_PORT));
        }

    }

    /**
     * Phoenix accepts traces only, so logs and metrics are not exported while the dev service
     * is enabled, whether or not its container is started.
     */
    static class PhoenixExportersRegistrar extends DevServicesRegistrar {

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
    @Import(PhoenixDevServicesRegistrar.class)
    static class PhoenixDevServiceConfiguration {}

}
