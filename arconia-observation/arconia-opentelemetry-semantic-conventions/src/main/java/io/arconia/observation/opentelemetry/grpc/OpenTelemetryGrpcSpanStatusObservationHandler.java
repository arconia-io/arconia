package io.arconia.observation.opentelemetry.grpc;

import io.micrometer.core.instrument.binder.grpc.GrpcClientObservationContext;
import io.micrometer.core.instrument.binder.grpc.GrpcServerObservationContext;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.tracing.handler.TracingObservationHandler;
import io.micrometer.tracing.otel.bridge.OtelSpan;
import io.opentelemetry.api.trace.StatusCode;

import io.arconia.core.annotations.Internal;

/**
 * {@link ObservationHandler} setting the status of gRPC spans to {@code Error} when the status code of the call
 * signals an error but no exception was recorded, as the OpenTelemetry Semantic Conventions require: every code
 * except {@code OK} for client spans, and the codes listed by the conventions for server spans.
 * <p>
 * Micrometer records an exception only when the status of the call carries one, and the tracing handler then
 * sets the {@code Error} status already. This handler must be registered after the tracing handler so that
 * it runs before the span ends.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/rpc/grpc/">OpenTelemetry Semantic Conventions for gRPC</a>
 */
@Internal
public final class OpenTelemetryGrpcSpanStatusObservationHandler implements ObservationHandler<Observation.Context> {

    @Override
    public void onStop(Observation.Context context) {
        if (context.getError() != null || !isErrorStatus(context)) {
            return;
        }
        TracingObservationHandler.TracingContext tracingContext = context.get(TracingObservationHandler.TracingContext.class);
        // Spans not from the OpenTelemetry bridge, such as the ones of the no-op tracer, are left alone.
        if (tracingContext != null && tracingContext.getSpan() instanceof OtelSpan otelSpan) {
            OtelSpan.toOtel(otelSpan).setStatus(StatusCode.ERROR);
        }
    }

    private static boolean isErrorStatus(Observation.Context context) {
        if (context instanceof GrpcClientObservationContext clientContext) {
            return GrpcStatusCodes.isClientError(clientContext.getStatusCode());
        }
        if (context instanceof GrpcServerObservationContext serverContext) {
            return GrpcStatusCodes.isServerError(serverContext.getStatusCode());
        }
        return false;
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof GrpcClientObservationContext || context instanceof GrpcServerObservationContext;
    }

}
