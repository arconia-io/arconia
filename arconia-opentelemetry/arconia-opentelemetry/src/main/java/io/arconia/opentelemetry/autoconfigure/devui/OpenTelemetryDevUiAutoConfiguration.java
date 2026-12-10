package io.arconia.opentelemetry.autoconfigure.devui;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.tracing.Tracer;
import io.opentelemetry.sdk.OpenTelemetrySdk;

import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

import io.arconia.core.ArconiaDocumentation;
import io.arconia.core.annotations.Incubating;
import io.arconia.dev.ui.api.DevUiModule;

/**
 * Contributes the OpenTelemetry module to the Dev UI.
 */
@AutoConfiguration
@ConditionalOnClass(DevUiModule.class)
@Incubating
public final class OpenTelemetryDevUiAutoConfiguration {

    @Bean
    DevUiModule openTelemetryDevUiModule(ConfigurableListableBeanFactory beanFactory) {
        OpenTelemetryDevUi openTelemetry = new OpenTelemetryDevUi(beanFactory);
        return DevUiModule.builder()
                .id("opentelemetry")
                .title("OpenTelemetry")
                .description("OpenTelemetry collects the traces, metrics, and logs of an application and exports them to an observability platform.")
                .icon("telescope")
                .documentation(ArconiaDocumentation.url("opentelemetry/"))
                .propertiesPrefix("arconia.otel")
                .library("OpenTelemetry SDK", OpenTelemetrySdk.class)
                .library("Micrometer", MeterRegistry.class)
                .library("Micrometer Tracing", Tracer.class)
                .status(openTelemetry::status)
                .items(openTelemetry::items)
                .page(openTelemetry.resourcePage(), openTelemetry::resourceCount)
                .page(openTelemetry.exportersPage(), openTelemetry::exporterCount)
                .build();
    }

}
