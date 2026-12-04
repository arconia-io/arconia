package io.arconia.dev.services.lgtm;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;
import org.testcontainers.grafana.LgtmStackContainer;
import org.testcontainers.utility.DockerImageName;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServiceCategories;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.core.ssl.SslBundleFiles;
import io.arconia.dev.services.lgtm.LgtmDevServicesAutoConfiguration.LgtmDevServicesRegistrar;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.OtlpConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.ConditionalOnOpenTelemetryLoggingExporter;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.ConditionalOnOpenTelemetryMetricsExporter;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.ConditionalOnOpenTelemetryTracingExporter;

/**
 * Auto-configuration for Grafana LGTM Dev Services.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@Conditional(LgtmDevServicesAutoConfiguration.OtlpExportEnabled.class)
@ConditionalOnDevServicesEnabled("lgtm")
@EnableConfigurationProperties(LgtmDevServicesProperties.class)
@Import(LgtmDevServicesRegistrar.class)
public final class LgtmDevServicesAutoConfiguration {

    static final String COMPATIBLE_IMAGE_NAME = "grafana/otel-lgtm";

    static final int GRAFANA_PORT = 3000;

    static final int OTLP_GRPC_PORT = 4317;

    static final int OTLP_HTTP_PORT = 4318;

    static final int LOKI_PORT = 3100;

    static final int TEMPO_PORT = 3200;

    static final int PROMETHEUS_PORT = 9090;

    /**
     * Path of the Tempo MCP server, which AI tools use to query traces.
     */
    static final String TEMPO_MCP_PATH = "/api/mcp";

    /**
     * Tempo accepts extra command line arguments from this environment variable. The MCP server
     * is off by default in the image and enabled here for AI tools to query traces.
     */
    static final String TEMPO_EXTRA_ARGS_ENV = "TEMPO_EXTRA_ARGS";

    static final String TEMPO_MCP_SERVER_ARG = "--query-frontend.mcp-server.enabled=true";

    /**
     * Prometheus accepts extra command line arguments from this environment variable. Ingesting the start time
     * of the OTLP metrics as a zero sample lets rates and increases count the first value of each series, which
     * matters for the few calls of an application in development.
     */
    static final String PROMETHEUS_EXTRA_ARGS_ENV = "PROMETHEUS_EXTRA_ARGS";

    static final String PROMETHEUS_START_TIME_ARG = "--enable-feature=created-timestamp-zero-ingestion";

    /**
     * The OpenTelemetry Collector accepts extra command line arguments from this environment variable,
     * separated by whitespace.
     */
    static final String OTELCOL_EXTRA_ARGS_ENV = "OTELCOL_EXTRA_ARGS";

    /**
     * Where the SSL files are copied in the container.
     */
    static final String SSL_DIRECTORY = "/arconia/ssl/";

    static final String GRAFANA_ADMIN_USER = "arconia";

    static final String GRAFANA_ADMIN_PASSWORD = "arconia";

    static LgtmStackContainer createContainer(LgtmDevServicesProperties properties, LgtmDashboards dashboards) {
        var container = new LgtmStackContainer(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME));
        container.withEnv("GF_USERS_DEFAULT_THEME", "system");
        container.withEnv("GF_SECURITY_ADMIN_USER", GRAFANA_ADMIN_USER);
        container.withEnv("GF_SECURITY_ADMIN_PASSWORD", GRAFANA_ADMIN_PASSWORD);
        container.withEnv(TEMPO_EXTRA_ARGS_ENV, TEMPO_MCP_SERVER_ARG);
        container.withEnv(PROMETHEUS_EXTRA_ARGS_ENV, PROMETHEUS_START_TIME_ARG);
        dashboards.applyTo(container);
        return container;
    }

    /**
     * Configure the OTLP receiver of the OpenTelemetry Collector to serve both its gRPC and HTTP ports over SSL,
     * with the certificate and key of the bundle. The settings are appended to the extra command line arguments
     * of the collector, keeping any configured through the environment. Grafana and the other components keep
     * serving plain HTTP, and the readiness check uses the health check port of the collector, which is unaffected.
     */
    static void configureSsl(LgtmStackContainer container, SslBundle bundle) {
        container.withCopyToContainer(SslBundleFiles.certificateChain(bundle), SSL_DIRECTORY + "server.crt");
        container.withCopyToContainer(SslBundleFiles.privateKey(bundle), SSL_DIRECTORY + "server.key");
        List<String> arguments = new ArrayList<>();
        String configuredArguments = container.getEnvMap().get(OTELCOL_EXTRA_ARGS_ENV);
        if (StringUtils.hasText(configuredArguments)) {
            arguments.add(configuredArguments.strip());
        }
        for (String protocol : List.of("grpc", "http")) {
            arguments.add("--set=receivers::otlp::protocols::%s::tls::cert_file=%sserver.crt".formatted(protocol, SSL_DIRECTORY));
            arguments.add("--set=receivers::otlp::protocols::%s::tls::key_file=%sserver.key".formatted(protocol, SSL_DIRECTORY));
        }
        container.withEnv(OTELCOL_EXTRA_ARGS_ENV, String.join(" ", arguments));
    }

    /**
     * The dev service is only started when the application exports at least one signal via OTLP,
     * since it would receive nothing otherwise. That is the case in tests using the Arconia
     * OpenTelemetry Spring Boot Starter for testing, which turns the export off.
     */
    static class OtlpExportEnabled extends AnyNestedCondition {

        OtlpExportEnabled() {
            super(ConfigurationPhase.PARSE_CONFIGURATION);
        }

        @ConditionalOnOpenTelemetryLoggingExporter("otlp")
        static class LogsExportEnabled {}

        @ConditionalOnOpenTelemetryMetricsExporter("otlp")
        static class MetricsExportEnabled {}

        @ConditionalOnOpenTelemetryTracingExporter("otlp")
        static class TracesExportEnabled {}

    }

    static class LgtmDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(LgtmDevServicesProperties.CONFIG_PREFIX, LgtmDevServicesProperties.class);

            registry.registerDevService(service -> service
                    .name("lgtm")
                    .title("Grafana LGTM")
                    .description("Observability platform based on OpenTelemetry for exploring logs, metrics, and traces with Grafana, Loki, Prometheus, and Tempo.")
                    .icon("chart-no-axes-combined")
                    .category(DevServiceCategories.OPENTELEMETRY)
                    .properties(properties)
                    // The dashboards are collected when the container is created, so that nothing is
                    // scanned for a dev service that is skipped or runs in a container already started.
                    .container(LgtmStackContainer.class, () -> createContainer(properties,
                            LgtmDashboards.collect(environment, getResourceLoader(), properties.getDashboards())))
                    .port(GRAFANA_PORT)
                    .additionalPort(OTLP_GRPC_PORT, properties.getOtlpGrpcPort())
                    .additionalPort(OTLP_HTTP_PORT, properties.getOtlpHttpPort())
                    .additionalPort(LOKI_PORT, properties.getLokiPort())
                    .additionalPort(TEMPO_PORT, properties.getTempoPort())
                    .additionalPort(PROMETHEUS_PORT, properties.getPrometheusPort())
                    .ssl(LgtmDevServicesAutoConfiguration::configureSsl)
                    .discovery(OtlpConnectionDetails.class, LgtmDiscoveredConnectionDetails::new)
                    .link("Grafana", GRAFANA_PORT)
                    .link("Prometheus", PROMETHEUS_PORT)
                    .link("Tempo MCP", TEMPO_PORT, TEMPO_MCP_PATH));
        }

    }

}
