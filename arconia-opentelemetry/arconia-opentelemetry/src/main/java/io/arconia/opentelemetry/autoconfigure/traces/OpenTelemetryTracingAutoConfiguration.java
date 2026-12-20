package io.arconia.opentelemetry.autoconfigure.traces;

import io.micrometer.tracing.exporter.SpanExportingPredicate;
import io.micrometer.tracing.exporter.SpanFilter;
import io.micrometer.tracing.exporter.SpanReporter;
import io.micrometer.tracing.otel.bridge.CompositeSpanExporter;
import io.micrometer.tracing.otel.bridge.OtelTracer;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.metrics.MeterProvider;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.api.trace.TracerProvider;
import io.opentelemetry.context.propagation.ContextPropagators;
import io.opentelemetry.context.propagation.TextMapPropagator;
import io.opentelemetry.sdk.common.Clock;
import io.opentelemetry.sdk.common.InternalTelemetryVersion;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.SdkTracerProviderBuilder;
import io.opentelemetry.sdk.trace.SpanLimits;
import io.opentelemetry.sdk.trace.SpanProcessor;
import io.opentelemetry.sdk.trace.export.BatchSpanProcessor;
import io.opentelemetry.sdk.trace.export.BatchSpanProcessorBuilder;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import io.opentelemetry.sdk.trace.samplers.Sampler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.micrometer.tracing.autoconfigure.MicrometerTracingAutoConfiguration;
import org.springframework.boot.micrometer.tracing.autoconfigure.NoopTracerAutoConfiguration;
import org.springframework.boot.micrometer.tracing.autoconfigure.TracingProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.util.CollectionUtils;

import io.arconia.opentelemetry.autoconfigure.traces.bridge.MicrometerTracingOpenTelemetryBridgeConfiguration;
import io.arconia.opentelemetry.autoconfigure.exporter.OpenTelemetryExporterAutoConfiguration;
import io.arconia.opentelemetry.autoconfigure.traces.propagation.OpenTelemetryPropagationConfiguration;

/**
 * Auto-configuration for OpenTelemetry tracing.
 * <p>
 * The context propagation and the Micrometer Tracing bridge are configured even when tracing is disabled,
 * so that a trace going through the application isn't split. Only the SDK producing the spans is left out.
 */
@AutoConfiguration(after = OpenTelemetryExporterAutoConfiguration.class,
        before = { MicrometerTracingAutoConfiguration.class, NoopTracerAutoConfiguration.class })
@ConditionalOnClass(OtelTracer.class)
@EnableConfigurationProperties({OpenTelemetryTracingProperties.class, TracingProperties.class})
@Import({
        MicrometerTracingOpenTelemetryBridgeConfiguration.class,
        OpenTelemetryPropagationConfiguration.PropagationWithoutBaggage.class,
        OpenTelemetryPropagationConfiguration.PropagationWithBaggage.class
})
public final class OpenTelemetryTracingAutoConfiguration {

    private static final String INSTRUMENTATION_SCOPE_NAME = "org.springframework.boot";

    private static final Logger logger = LoggerFactory.getLogger(OpenTelemetryTracingAutoConfiguration.class);

    OpenTelemetryTracingAutoConfiguration(TracingProperties tracingProperties) {
        if (!CollectionUtils.isEmpty(tracingProperties.getBaggage().getLocalFields())) {
            logger.warn("The 'management.tracing.baggage.local-fields' property has no effect with OpenTelemetry, which has no local baggage fields. You can remove it.");
        }
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnOpenTelemetryTracing
    SdkTracerProvider otelSdkTracerProvider(Clock clock,
                                            Resource resource,
                                            Sampler sampler,
                                            SpanLimits spanLimits,
                                            ObjectProvider<SpanProcessor> spanProcessors,
                                            ObjectProvider<OpenTelemetryTracerProviderBuilderCustomizer> customizers
    ) {
        SdkTracerProviderBuilder builder = SdkTracerProvider.builder()
                .setResource(resource)
                .setSampler(sampler)
                .setClock(clock)
                .setSpanLimits(spanLimits);
        spanProcessors.orderedStream().forEach(builder::addSpanProcessor);
        customizers.orderedStream().forEach((customizer) -> customizer.customize(builder));
        return builder.build();
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnOpenTelemetryTracing
    Sampler otelSampler(OpenTelemetryTracingProperties properties, TracingProperties tracingProperties) {
        return switch (properties.getSampling().getStrategy()) {
            case ALWAYS_ON -> Sampler.alwaysOn();
            case ALWAYS_OFF -> Sampler.alwaysOff();
            case TRACE_ID_RATIO -> Sampler.traceIdRatioBased(tracingProperties.getSampling().getProbability());
            case PARENT_BASED_ALWAYS_ON -> Sampler.parentBased(Sampler.alwaysOn());
            case PARENT_BASED_ALWAYS_OFF -> Sampler.parentBased(Sampler.alwaysOff());
            case PARENT_BASED_TRACE_ID_RATIO -> Sampler.parentBased(Sampler.traceIdRatioBased(tracingProperties.getSampling().getProbability()));
        };
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnOpenTelemetryTracing
    SpanLimits otelSpanLimits(OpenTelemetryTracingProperties properties) {
        return SpanLimits.builder()
                .setMaxAttributeValueLength(properties.getLimits().getMaxAttributeValueLength())
                .setMaxNumberOfAttributes(properties.getLimits().getMaxNumberOfAttributes())
                .setMaxNumberOfEvents(properties.getLimits().getMaxNumberOfEvents())
                .setMaxNumberOfLinks(properties.getLimits().getMaxNumberOfLinks())
                .setMaxNumberOfAttributesPerEvent(properties.getLimits().getMaxNumberOfAttributesPerEvent())
                .setMaxNumberOfAttributesPerLink(properties.getLimits().getMaxNumberOfAttributesPerLink())
                .build();
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnOpenTelemetryTracing
    BatchSpanProcessor otelSpanProcessor(OpenTelemetryTracingProperties properties,
                                         ObjectProvider<SpanExporter> spanExporters,
                                         ObjectProvider<SpanExportingPredicate> spanExportingPredicates,
                                         ObjectProvider<SpanReporter> spanReporters,
                                         ObjectProvider<SpanFilter> spanFilters,
                                         ObjectProvider<MeterProvider> meterProvider
    ) {
        SpanExporter spanExporter = new CompositeSpanExporter(spanExporters.orderedStream().toList(), spanExportingPredicates.orderedStream().toList(),
                spanReporters.orderedStream().toList(), spanFilters.orderedStream().toList());
        BatchSpanProcessorBuilder spanProcessorBuilder = BatchSpanProcessor.builder(spanExporter)
                .setExportUnsampledSpans(properties.getProcessor().isExportUnsampledSpans())
                .setExporterTimeout(properties.getProcessor().getExportTimeout())
                .setScheduleDelay(properties.getProcessor().getScheduleDelay())
                .setMaxExportBatchSize(properties.getProcessor().getMaxExportBatchSize())
                .setMaxQueueSize(properties.getProcessor().getMaxQueueSize());
        if (properties.getProcessor().isMetrics()) {
            meterProvider.ifAvailable(spanProcessorBuilder::setMeterProvider);
            spanProcessorBuilder.setInternalTelemetryVersion(InternalTelemetryVersion.LATEST);
        }
        return spanProcessorBuilder.build();
    }

    @Bean
    @ConditionalOnMissingBean
    ContextPropagators otelContextPropagators(ObjectProvider<TextMapPropagator> textMapPropagators) {
        return ContextPropagators.create(TextMapPropagator.composite(textMapPropagators.orderedStream().toList()));
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnOpenTelemetryTracing
    Tracer otelTracer(OpenTelemetry openTelemetry) {
        return openTelemetry.getTracer(INSTRUMENTATION_SCOPE_NAME, SpringBootVersion.getVersion());
    }

    /**
     * Creates no spans when tracing is disabled, and keeps the span of the caller, if any, as the current one.
     */
    @Bean
    @ConditionalOnMissingBean
    Tracer noopOtelTracer() {
        return TracerProvider.noop().get(INSTRUMENTATION_SCOPE_NAME);
    }

}
