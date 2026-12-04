package io.arconia.dev.services.opentelemetry.collector;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.testcontainers.containers.GenericContainer;

import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;
import io.arconia.dev.services.tests.DevServiceContainers;
import io.arconia.dev.services.tests.SslTestCertificates;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.Protocol;
import io.arconia.opentelemetry.autoconfigure.logs.exporter.otlp.OtlpLoggingConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.metrics.exporter.otlp.OtlpMetricsConnectionDetails;
import io.arconia.opentelemetry.autoconfigure.traces.exporter.otlp.OtlpTracingConnectionDetails;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link OtelCollectorDevServicesAutoConfiguration}.
 */
class OtelCollectorDevServicesAutoConfigurationTests extends BaseDevServicesAutoConfigurationTests {

    OtelCollectorDevServicesAutoConfigurationTests() {
        super(OtelCollectorDevServicesAutoConfiguration.class, "otel-collector", ArconiaOtelCollectorContainer.class, OtlpTracingConnectionDetails.class);
    }

    @Override
    protected GenericContainer<?> createDiscoverableContainer(String ownerId) {
        var properties = new OtelCollectorDevServicesProperties();
        return asDiscoverableContainer(new ArconiaOtelCollectorContainer(properties), properties, ownerId);
    }

    @Override
    protected Map<String, Integer> additionalFixedPortProperties() {
        return Map.of("otlp-grpc-port", ArconiaOtelCollectorContainer.OTLP_GRPC_PORT);
    }

    @Override
    protected void assertDiscoveredConnectionDetails(AssertableApplicationContext context, GenericContainer<?> discoveredContainer) {
        assertThat(context).hasSingleBean(OtlpMetricsConnectionDetails.class);
        assertThat(context).hasSingleBean(OtlpLoggingConnectionDetails.class);
        ArconiaOtelCollectorContainer container = (ArconiaOtelCollectorContainer) discoveredContainer;
        OtlpTracingConnectionDetails connectionDetails = context.getBean(OtlpTracingConnectionDetails.class);
        assertThat(connectionDetails.getTracesUrl(Protocol.HTTP_PROTOBUF))
                .isEqualTo("http://%s:%d".formatted(container.getHost(), container.getMappedPort(ArconiaOtelCollectorContainer.OTLP_HTTP_PORT)) + OtlpTracingConnectionDetails.TRACES_PATH);
        assertThat(connectionDetails.getTracesUrl(Protocol.GRPC)).isEqualTo("http://%s:%d".formatted(container.getHost(), container.getMappedPort(ArconiaOtelCollectorContainer.OTLP_GRPC_PORT)));

        // The Spring Boot OTLP support connects to the discovered container too, as to a container it starts itself.
        String httpUrl = "http://%s:%d".formatted(container.getHost(), container.getMappedPort(ArconiaOtelCollectorContainer.OTLP_HTTP_PORT));
        String grpcUrl = "http://%s:%d".formatted(container.getHost(), container.getMappedPort(ArconiaOtelCollectorContainer.OTLP_GRPC_PORT));
        assertThat(context.getBean(org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.otlp.OtlpTracingConnectionDetails.class)
                .getUrl(org.springframework.boot.micrometer.tracing.opentelemetry.autoconfigure.otlp.Transport.HTTP))
                .isEqualTo(httpUrl + "/v1/traces");
        assertThat(context.getBean(org.springframework.boot.micrometer.metrics.autoconfigure.export.otlp.OtlpMetricsConnectionDetails.class).getUrl())
                .isEqualTo(httpUrl + "/v1/metrics");
        assertThat(context.getBean(org.springframework.boot.opentelemetry.autoconfigure.logging.otlp.OtlpLoggingConnectionDetails.class)
                .getUrl(org.springframework.boot.opentelemetry.autoconfigure.logging.otlp.Transport.GRPC))
                .isEqualTo(grpcUrl + "/v1/logs");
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
                .run(context -> assertThat(context).doesNotHaveBean(ArconiaOtelCollectorContainer.class));
    }

    @Test
    void sslApplied() {
        getContextRunner()
                .withPropertyValues(SslTestCertificates.pemProperties(getServiceName()))
                .run(context -> {
                    var container = (ArconiaOtelCollectorContainer) context.getBean(getContainerClass());
                    String directory = OtelCollectorDevServicesAutoConfiguration.SSL_DIRECTORY;
                    assertThat(container.getCommandParts()).containsExactly(
                            "--config", OtelCollectorDevServicesAutoConfiguration.CONFIG_FILE,
                            "--set=receivers::otlp::protocols::grpc::tls::cert_file=" + directory + "server.crt",
                            "--set=receivers::otlp::protocols::grpc::tls::key_file=" + directory + "server.key",
                            "--set=receivers::otlp::protocols::http::tls::cert_file=" + directory + "server.crt",
                            "--set=receivers::otlp::protocols::http::tls::key_file=" + directory + "server.key");
                    assertThat(DevServiceContainers.copiedFiles(container)).containsValues(directory + "server.crt", directory + "server.key");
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
