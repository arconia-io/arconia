package io.arconia.observation.opentelemetry.grpc;

import io.grpc.Status;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.handler.DefaultTracingObservationHandler;
import io.micrometer.tracing.handler.PropagatingReceiverTracingObservationHandler;
import io.micrometer.tracing.handler.PropagatingSenderTracingObservationHandler;
import io.micrometer.tracing.otel.bridge.OtelCurrentTraceContext;
import io.micrometer.tracing.otel.bridge.OtelPropagator;
import io.micrometer.tracing.otel.bridge.OtelTracer;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.context.propagation.ContextPropagators;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.StatusData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryGrpcSpanStatusObservationHandler}.
 */
class OpenTelemetryGrpcSpanStatusObservationHandlerTests {

    private final InMemorySpanExporter spanExporter = InMemorySpanExporter.create();

    private final SdkTracerProvider tracerProvider = SdkTracerProvider.builder()
            .addSpanProcessor(SimpleSpanProcessor.create(spanExporter))
            .build();

    private final ObservationRegistry registry = ObservationRegistry.create();

    OpenTelemetryGrpcSpanStatusObservationHandlerTests() {
        OtelTracer tracer = new OtelTracer(tracerProvider.get("test"), new OtelCurrentTraceContext(), event -> {});
        OtelPropagator propagator = new OtelPropagator(ContextPropagators.noop(), tracerProvider.get("test"));
        // Registered after the tracing handlers, as Spring Boot does, so that it runs before the span ends.
        registry.observationConfig()
                .observationHandler(new ObservationHandler.FirstMatchingCompositeObservationHandler(
                        new PropagatingSenderTracingObservationHandler<>(tracer, propagator),
                        new PropagatingReceiverTracingObservationHandler<>(tracer, propagator),
                        new DefaultTracingObservationHandler(tracer)))
                .observationHandler(new OpenTelemetryGrpcSpanStatusObservationHandler());
    }

    @AfterEach
    void tearDown() {
        tracerProvider.close();
    }

    @Test
    void clientSpanIsErrorForEveryCodeButOk() {
        assertThat(observe(OpenTelemetryGrpcClientObservationConventionTests.context(Status.Code.NOT_FOUND)).getStatusCode())
                .isEqualTo(StatusCode.ERROR);
    }

    @Test
    void clientSpanIsUnsetForOk() {
        assertThat(observe(OpenTelemetryGrpcClientObservationConventionTests.context(Status.Code.OK)).getStatusCode())
                .isEqualTo(StatusCode.UNSET);
    }

    @Test
    void serverSpanIsErrorForServerError() {
        assertThat(observe(OpenTelemetryGrpcServerObservationConventionTests.context(Status.Code.INTERNAL)).getStatusCode())
                .isEqualTo(StatusCode.ERROR);
    }

    @Test
    void serverSpanIsUnsetForOtherCodes() {
        assertThat(observe(OpenTelemetryGrpcServerObservationConventionTests.context(Status.Code.NOT_FOUND)).getStatusCode())
                .isEqualTo(StatusCode.UNSET);
    }

    @Test
    void supportsOnlyGrpcContexts() {
        OpenTelemetryGrpcSpanStatusObservationHandler handler = new OpenTelemetryGrpcSpanStatusObservationHandler();

        assertThat(handler.supportsContext(OpenTelemetryGrpcClientObservationConventionTests.context(Status.Code.OK))).isTrue();
        assertThat(handler.supportsContext(OpenTelemetryGrpcServerObservationConventionTests.context(Status.Code.OK))).isTrue();
        assertThat(handler.supportsContext(new Observation.Context())).isFalse();
    }

    private StatusData observe(Observation.Context context) {
        Observation.createNotStarted("grpc", () -> context, registry).start().stop();

        assertThat(spanExporter.getFinishedSpanItems()).hasSize(1);
        return spanExporter.getFinishedSpanItems().getFirst().getStatus();
    }

}
