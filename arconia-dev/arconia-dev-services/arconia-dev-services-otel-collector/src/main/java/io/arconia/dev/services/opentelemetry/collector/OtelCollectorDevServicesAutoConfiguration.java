package io.arconia.dev.services.opentelemetry.collector;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServiceCategories;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.opentelemetry.autoconfigure.exporter.otlp.ConditionalOnOtlpExport;

/**
 * Auto-configuration for OpenTelemetry Collector Dev Services.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("otel-collector")
@EnableConfigurationProperties(OtelCollectorDevServicesProperties.class)
public final class OtelCollectorDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "otel-collector";

    /**
     * A class of Arconia OpenTelemetry, which tells whether the application exports its
     * telemetry with it.
     */
    static final String ARCONIA_OPENTELEMETRY_CLASS = "io.arconia.opentelemetry.autoconfigure.exporter.otlp.ConditionalOnOtlpExport";

    /**
     * With Arconia OpenTelemetry, the dev service is started when the application exports at
     * least one signal via OTLP, since it would receive nothing otherwise. The condition reading
     * the Arconia configuration is declared on a nested class, which is only looked at when
     * Arconia OpenTelemetry is present.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = ARCONIA_OPENTELEMETRY_CLASS)
    static class ArconiaOpenTelemetryConfiguration {

        @Configuration(proxyBeanMethods = false)
        @ConditionalOnOtlpExport
        @Import(OtelCollectorDevServicesRegistrar.class)
        static class OtlpExportConfiguration {}

    }

    /**
     * Without Arconia OpenTelemetry, the dev service is always started: the application may
     * export its telemetry with Spring Boot, the OpenTelemetry Java agent, or another library,
     * which the dev service can't tell apart from none.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnMissingClass(ARCONIA_OPENTELEMETRY_CLASS)
    @Import(OtelCollectorDevServicesRegistrar.class)
    static class OtherOpenTelemetryConfiguration {}

    static class OtelCollectorDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(OtelCollectorDevServicesProperties.CONFIG_PREFIX, OtelCollectorDevServicesProperties.class);

            registry.registerDevService(service -> service
                    .name(SERVICE_NAME)
                    .title("OpenTelemetry Collector")
                    .description("Vendor-agnostic service for receiving, processing, and exporting telemetry data.")
                    .icon("telescope")
                    .category(DevServiceCategories.OPENTELEMETRY)
                    .properties(properties)
                    .container(ArconiaOtelCollectorContainer.class, () -> new ArconiaOtelCollectorContainer(properties))
                    .port(ArconiaOtelCollectorContainer.OTLP_HTTP_PORT)
                    .additionalPort(ArconiaOtelCollectorContainer.OTLP_GRPC_PORT, properties.getOtlpGrpcPort())
                    .serviceConnectionName(ArconiaOtelCollectorContainer.COMPATIBLE_IMAGE_NAME));
        }

    }

}
