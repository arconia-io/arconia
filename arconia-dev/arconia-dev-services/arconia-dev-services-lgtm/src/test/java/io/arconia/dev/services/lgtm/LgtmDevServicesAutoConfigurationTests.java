package io.arconia.dev.services.lgtm;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.mock.env.MockEnvironment;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.grafana.LgtmStackContainer;

import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;
import io.arconia.dev.services.tests.DevServiceContainers;
import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;
import io.arconia.dev.services.tests.SslTestCertificates;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.otlp.OtlpLoggingConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.otlp.OtlpMetricsConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp.OtlpTracingConnectionDetails;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link LgtmDevServicesAutoConfiguration}.
 */
class LgtmDevServicesAutoConfigurationTests extends BaseDevServicesAutoConfigurationTests {

    LgtmDevServicesAutoConfigurationTests() {
        super(LgtmDevServicesAutoConfiguration.class, "lgtm", LgtmStackContainer.class, OtlpTracingConnectionDetails.class);
    }

    @Override
    protected GenericContainer<?> createDiscoverableContainer(String ownerId) {
        var properties = new LgtmDevServicesProperties();
        var dashboards = LgtmDashboards.collect(new MockEnvironment(), new DefaultResourceLoader(), properties.getDashboards());
        return asDiscoverableContainer(LgtmDevServicesAutoConfiguration.createContainer(properties, dashboards), properties, ownerId);
    }

    @Override
    protected Map<String, Integer> additionalFixedPortProperties() {
        return Map.of(
                "otlp-grpc-port", LgtmDevServicesAutoConfiguration.OTLP_GRPC_PORT,
                "otlp-http-port", LgtmDevServicesAutoConfiguration.OTLP_HTTP_PORT,
                "loki-port", LgtmDevServicesAutoConfiguration.LOKI_PORT,
                "tempo-port", LgtmDevServicesAutoConfiguration.TEMPO_PORT,
                "prometheus-port", LgtmDevServicesAutoConfiguration.PROMETHEUS_PORT);
    }

    @Override
    protected void assertDiscoveredConnectionDetails(AssertableApplicationContext context, GenericContainer<?> discoveredContainer) {
        assertThat(context).hasSingleBean(OtlpMetricsConnectionDetails.class);
        assertThat(context).hasSingleBean(OtlpLoggingConnectionDetails.class);
        LgtmStackContainer container = (LgtmStackContainer) discoveredContainer;
        OtlpTracingConnectionDetails connectionDetails = context.getBean(OtlpTracingConnectionDetails.class);
        assertThat(connectionDetails.getTracesUrl(Protocol.HTTP_PROTOBUF))
                .isEqualTo(container.getOtlpHttpUrl() + OtlpTracingConnectionDetails.TRACES_PATH);
        assertThat(connectionDetails.getTracesUrl(Protocol.GRPC)).isEqualTo(container.getOtlpGrpcUrl());

        // The Spring Boot OTLP support connects to the discovered container too, as to a container it starts itself.
        assertThat(context.getBean(org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.otlp.OtlpTracingConnectionDetails.class)
                .getUrl(org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.otlp.Transport.HTTP))
                .isEqualTo(container.getOtlpHttpUrl() + "/v1/traces");
        assertThat(context.getBean(org.springframework.boot.micrometer.metrics.autoconfigure.export.otlp.OtlpMetricsConnectionDetails.class).getUrl())
                .isEqualTo(container.getOtlpHttpUrl() + "/v1/metrics");
        assertThat(context.getBean(org.springframework.boot.opentelemetry.autoconfigure.logging.otlp.OtlpLoggingConnectionDetails.class)
                .getUrl(org.springframework.boot.opentelemetry.autoconfigure.logging.otlp.Transport.GRPC))
                .isEqualTo(container.getOtlpGrpcUrl() + "/v1/logs");
    }

    @Test
    void connectionDetailsAvailableForSpringBootOpenTelemetry() {
        getContextRunner()
                .withConfiguration(AutoConfigurations.of(ServiceConnectionAutoConfiguration.class))
                .withSystemProperties("arconia.bootstrap.mode=test")
                .run(context -> {
                    assertThat(context).hasSingleBean(org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.otlp.OtlpTracingConnectionDetails.class);
                    assertThat(context).hasSingleBean(org.springframework.boot.micrometer.metrics.autoconfigure.export.otlp.OtlpMetricsConnectionDetails.class);
                    assertThat(context).hasSingleBean(org.springframework.boot.opentelemetry.autoconfigure.logging.otlp.OtlpLoggingConnectionDetails.class);
                });
    }

    @Test
    void activatedWithoutArconiaOpenTelemetryWhateverTheExportConfiguration() {
        // Without Arconia OpenTelemetry, there is no telling whether and how the application exports its telemetry.
        getContextRunner()
                .withClassLoader(new FilteredClassLoader("io.arconia.opentelemetry"))
                .withPropertyValues("arconia.otel.exporter.type=none", "management.tracing.export.enabled=false")
                .run(context -> assertThat(context).hasSingleBean(getContainerClass()));
    }

    @Test
    void autoConfigurationNotActivatedWhenOpenTelemetryDisabled() {
        getContextRunner()
                .withPropertyValues("arconia.otel.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(LgtmStackContainer.class));
    }

    @Test
    void tempoMcpServerEnabledInContainer() {
        var properties = new LgtmDevServicesProperties();
        var dashboards = LgtmDashboards.collect(new MockEnvironment(), new DefaultResourceLoader(), properties.getDashboards());
        var container = LgtmDevServicesAutoConfiguration.createContainer(properties, dashboards);
        assertThat(container.getEnvMap())
                .containsEntry(LgtmDevServicesAutoConfiguration.TEMPO_EXTRA_ARGS_ENV, LgtmDevServicesAutoConfiguration.TEMPO_MCP_SERVER_ARG);
    }

    @Test
    void prometheusStartTimeIngestionEnabledInContainer() {
        var properties = new LgtmDevServicesProperties();
        var dashboards = LgtmDashboards.collect(new MockEnvironment(), new DefaultResourceLoader(), properties.getDashboards());
        var container = LgtmDevServicesAutoConfiguration.createContainer(properties, dashboards);
        assertThat(container.getEnvMap())
                .containsEntry(LgtmDevServicesAutoConfiguration.PROMETHEUS_EXTRA_ARGS_ENV, LgtmDevServicesAutoConfiguration.PROMETHEUS_START_TIME_ARG);
    }

    @Test
    void configuredTempoAndPrometheusArgumentsAddedToTheOnesOfTheDevService() {
        getContextRunner()
                .withPropertyValues(
                        "arconia.dev.services.lgtm.environment[TEMPO_EXTRA_ARGS]=--log.level=debug",
                        "arconia.dev.services.lgtm.environment[PROMETHEUS_EXTRA_ARGS]=--enable-feature=exemplar-storage")
                .run(context -> {
                    var container = (ArconiaLgtmContainer) context.getBean(LgtmStackContainer.class);
                    container.configure();
                    assertThat(container.getEnvMap())
                            .containsEntry(LgtmDevServicesAutoConfiguration.TEMPO_EXTRA_ARGS_ENV,
                                    LgtmDevServicesAutoConfiguration.TEMPO_MCP_SERVER_ARG + " --log.level=debug")
                            .containsEntry(LgtmDevServicesAutoConfiguration.PROMETHEUS_EXTRA_ARGS_ENV,
                                    LgtmDevServicesAutoConfiguration.PROMETHEUS_START_TIME_ARG + " --enable-feature=exemplar-storage");
                });
    }

    @Test
    void configuredArgumentOfTheDevServiceNotRepeated() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.lgtm.environment[TEMPO_EXTRA_ARGS]="
                        + LgtmDevServicesAutoConfiguration.TEMPO_MCP_SERVER_ARG + " --log.level=debug")
                .run(context -> {
                    var container = (ArconiaLgtmContainer) context.getBean(LgtmStackContainer.class);
                    container.configure();
                    assertThat(container.getEnvMap()).containsEntry(LgtmDevServicesAutoConfiguration.TEMPO_EXTRA_ARGS_ENV,
                            LgtmDevServicesAutoConfiguration.TEMPO_MCP_SERVER_ARG + " --log.level=debug");
                });
    }

    @Test
    void grafanaAdminCredentialsConfiguredInContainer() {
        var properties = new LgtmDevServicesProperties();
        var dashboards = LgtmDashboards.collect(new MockEnvironment(), new DefaultResourceLoader(), properties.getDashboards());
        var container = LgtmDevServicesAutoConfiguration.createContainer(properties, dashboards);
        assertThat(container.getEnvMap())
                .containsEntry("GF_SECURITY_ADMIN_USER", LgtmDevServicesAutoConfiguration.GRAFANA_ADMIN_USER)
                .containsEntry("GF_SECURITY_ADMIN_PASSWORD", LgtmDevServicesAutoConfiguration.GRAFANA_ADMIN_PASSWORD);
    }

    @Test
    @DisabledIfDockerUnavailable
    void grafanaAdminSignsInWithArconiaCredentials() {
        contextRunnerWithContainerLifecycle().run(context -> {
            var container = context.getBean(LgtmStackContainer.class);
            var credentials = Base64.getEncoder().encodeToString("%s:%s".formatted(
                    LgtmDevServicesAutoConfiguration.GRAFANA_ADMIN_USER, LgtmDevServicesAutoConfiguration.GRAFANA_ADMIN_PASSWORD)
                    .getBytes(StandardCharsets.UTF_8));
            var request = HttpRequest.newBuilder().uri(URI.create(container.getGrafanaHttpUrl() + "/api/user"))
                    .header("Authorization", "Basic " + credentials)
                    .GET().build();

            try (var client = HttpClient.newHttpClient()) {
                var response = client.send(request, HttpResponse.BodyHandlers.ofString());
                assertThat(response.statusCode()).isEqualTo(200);
                assertThat(response.body()).contains("\"login\":\"arconia\"");
            }
        });
    }

    @Test
    @DisabledIfDockerUnavailable
    void devServiceLinksExposeGrafanaPrometheusAndTempoMcpUrls() {
        contextRunnerWithContainerLifecycle().run(context -> {
            var container = context.getBean(getContainerClass());
            List<DevServiceLink> links = context.getBean(DevServiceRegistration.class).getLinks();
            assertThat(links).extracting(DevServiceLink::label)
                    .containsExactly("Grafana", "Prometheus", "Tempo MCP");
            assertThat(links).allSatisfy(link -> assertThat(link.url()).startsWith("http://" + container.getHost() + ":"));
            assertThat(links).filteredOn(link -> link.label().equals("Tempo MCP"))
                    .singleElement().satisfies(link -> assertThat(link.url()).endsWith(LgtmDevServicesAutoConfiguration.TEMPO_MCP_PATH));
        });
    }

    @Test
    @DisabledIfDockerUnavailable
    void tempoMcpServerAnswersInitializeRequests() {
        contextRunnerWithContainerLifecycle().run(context -> {
            var container = context.getBean(getContainerClass());
            var mcpUrl = "http://%s:%d%s".formatted(container.getHost(),
                    container.getMappedPort(LgtmDevServicesAutoConfiguration.TEMPO_PORT), LgtmDevServicesAutoConfiguration.TEMPO_MCP_PATH);
            var initialize = """
                    {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"arconia-tests","version":"1"}}}
                    """;
            var request = HttpRequest.newBuilder().uri(URI.create(mcpUrl))
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json, text/event-stream")
                    .POST(HttpRequest.BodyPublishers.ofString(initialize))
                    .build();

            try (var client = HttpClient.newHttpClient()) {
                var response = client.send(request, HttpResponse.BodyHandlers.ofString());
                assertThat(response.statusCode()).isEqualTo(200);
                assertThat(response.body()).contains("serverInfo");
            }
        });
    }

    @Test
    @DisabledIfDockerUnavailable
    void grafanaDashboardsReplaceTheBundledOnes() {
        contextRunnerWithContainerLifecycle().run(context -> {
            var container = context.getBean(getContainerClass());
            var grafanaUrl = "http://%s:%d".formatted(container.getHost(),
                    container.getMappedPort(LgtmDevServicesAutoConfiguration.GRAFANA_PORT));
            var request = HttpRequest.newBuilder().uri(URI.create(grafanaUrl + "/api/search")).GET().build();

            try (var client = HttpClient.newHttpClient()) {
                var response = client.send(request, HttpResponse.BodyHandlers.ofString());
                assertThat(response.statusCode()).isEqualTo(200);
                assertThat(response.body())
                        .containsAnyOf("arconia-jvm-micrometer", "arconia-jvm-opentelemetry")
                        .contains("arconia-logging")
                        .contains("Spring Boot Test Dashboard")
                        .doesNotContain("JVM Overview (OpenTelemetry)")
                        .doesNotContain("RED Metrics");
            }
        });
    }

    @Test
    void dashboardsNotCollectedWhenNoSignalIsExported() {
        getContextRunner()
                .withPropertyValues(
                        "arconia.otel.exporter.type=none",
                        "arconia.dev.services.lgtm.dashboards.home=missing.json")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(LgtmStackContainer.class));
    }

    @Test
    void sslApplied() {
        getContextRunner()
                .withPropertyValues(SslTestCertificates.pemProperties(getServiceName()))
                .run(context -> {
                    var container = (LgtmStackContainer) context.getBean(getContainerClass());
                    String directory = LgtmDevServicesAutoConfiguration.SSL_DIRECTORY;
                    assertThat(container.getEnvMap().get(LgtmDevServicesAutoConfiguration.OTELCOL_EXTRA_ARGS_ENV)).isEqualTo(String.join(" ",
                            "--set=receivers::otlp::protocols::grpc::tls::cert_file=" + directory + "server.crt",
                            "--set=receivers::otlp::protocols::grpc::tls::key_file=" + directory + "server.key",
                            "--set=receivers::otlp::protocols::http::tls::cert_file=" + directory + "server.crt",
                            "--set=receivers::otlp::protocols::http::tls::key_file=" + directory + "server.key"));
                    assertThat(DevServiceContainers.copiedFiles(container)).containsValues(directory + "server.crt", directory + "server.key");
                });
    }

    @Test
    void sslAppendedToConfiguredCollectorArguments() {
        getContextRunner()
                .withPropertyValues(SslTestCertificates.pemProperties(getServiceName()))
                .withPropertyValues("arconia.dev.services.lgtm.environment[OTELCOL_EXTRA_ARGS]=--feature-gates=+example")
                .run(context -> {
                    var container = (LgtmStackContainer) context.getBean(getContainerClass());
                    assertThat(container.getEnvMap().get(LgtmDevServicesAutoConfiguration.OTELCOL_EXTRA_ARGS_ENV))
                            .startsWith("--feature-gates=+example --set=receivers::otlp::protocols::grpc::tls::cert_file=");
                });
    }

    @Test
    void notActivatedWhenNoSignalIsExported() {
        getContextRunner()
                .withPropertyValues(
                        "management.logging.export.enabled=false",
                        "management.defaults.metrics.export.enabled=false",
                        "management.tracing.export.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(getContainerClass()));
    }

    @Test
    void notActivatedWhenNoSignalIsExportedViaOtlp() {
        getContextRunner()
                .withPropertyValues("arconia.otel.exporter.type=console")
                .run(context -> assertThat(context).doesNotHaveBean(getContainerClass()));
    }

    @Test
    void activatedWhenOneSignalIsExported() {
        getContextRunner()
                .withPropertyValues(
                        "management.logging.export.enabled=false",
                        "management.defaults.metrics.export.enabled=false")
                .run(context -> assertThat(context).hasSingleBean(getContainerClass()));
    }

}
