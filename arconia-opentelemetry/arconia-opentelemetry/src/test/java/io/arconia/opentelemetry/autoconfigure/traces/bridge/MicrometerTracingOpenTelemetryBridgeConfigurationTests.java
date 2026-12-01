package io.arconia.opentelemetry.autoconfigure.traces.bridge;

import io.micrometer.tracing.otel.bridge.EventPublishingContextWrapper;
import io.micrometer.tracing.otel.bridge.OtelPropagator;
import io.micrometer.tracing.otel.bridge.Slf4JEventListener;
import io.micrometer.tracing.propagation.Propagator;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.api.trace.TraceFlags;
import io.opentelemetry.api.trace.TraceState;
import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.common.Clock;
import io.opentelemetry.sdk.resources.Resource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.arconia.opentelemetry.autoconfigure.traces.OpenTelemetryTracingAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link MicrometerTracingOpenTelemetryBridgeConfiguration}.
 */
class MicrometerTracingOpenTelemetryBridgeConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenTelemetryTracingAutoConfiguration.class))
            .withBean(Clock.class, Clock::getDefault)
            .withBean(Resource.class, Resource::empty)
            .withBean(OpenTelemetry.class, OpenTelemetry::noop);

    private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

    private static final String SPAN_ID = "00f067aa0ba902b7";

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void putsTraceAndSpanIdsInMdcUnderDefaultKeys() {
        contextRunner.run(context -> {
            attachScope(context.getBean(Slf4JEventListener.class));

            assertThat(MDC.get("traceId")).isEqualTo(TRACE_ID);
            assertThat(MDC.get("spanId")).isEqualTo(SPAN_ID);
        });
    }

    @Test
    void putsTraceAndSpanIdsInMdcUnderConfiguredKeys() {
        contextRunner
            .withPropertyValues("management.tracing.mdc.trace-id-key=trace_id", "management.tracing.mdc.span-id-key=span_id")
            .run(context -> {
                attachScope(context.getBean(Slf4JEventListener.class));

                assertThat(MDC.get("trace_id")).isEqualTo(TRACE_ID);
                assertThat(MDC.get("span_id")).isEqualTo(SPAN_ID);
                assertThat(MDC.get("traceId")).isNull();
                assertThat(MDC.get("spanId")).isNull();
            });
    }

    private static void attachScope(Slf4JEventListener listener) {
        SpanContext spanContext = SpanContext.create(TRACE_ID, SPAN_ID, TraceFlags.getSampled(), TraceState.getDefault());
        listener.onEvent(new EventPublishingContextWrapper.ScopeAttachedEvent(Context.root().with(Span.wrap(spanContext))));
    }

    @Test
    void propagatorAvailableByDefault() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(Propagator.class);
            assertThat(context.getBean(Propagator.class)).isInstanceOf(OtelPropagator.class);
        });
    }

    @Test
    void customPropagatorTakesPrecedence() {
        contextRunner
            .withUserConfiguration(CustomPropagatorConfiguration.class)
            .run(context -> {
                assertThat(context).hasSingleBean(Propagator.class);
                assertThat(context).hasBean("customPropagator");
                assertThat(context).doesNotHaveBean(OtelPropagator.class);
            });
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomPropagatorConfiguration {

        @Bean
        Propagator customPropagator() {
            return mock(Propagator.class);
        }

    }

}
