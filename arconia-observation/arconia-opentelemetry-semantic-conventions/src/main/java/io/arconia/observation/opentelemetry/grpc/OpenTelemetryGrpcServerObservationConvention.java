package io.arconia.observation.opentelemetry.grpc;

import io.grpc.Status;
import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.micrometer.core.instrument.binder.grpc.GrpcServerObservationContext;
import io.micrometer.core.instrument.binder.grpc.GrpcServerObservationConvention;
import io.opentelemetry.semconv.ErrorAttributes;
import io.opentelemetry.semconv.ServerAttributes;

import io.arconia.core.annotations.Incubating;

/**
 * Convention for the observations of gRPC calls received by the application, following the stable
 * OpenTelemetry Semantic Conventions for gRPC.
 * <p>
 * The {@code server.address} and {@code server.port} attributes are recorded on spans only,
 * since the conventions make them opt-in for the metric.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/rpc/grpc/">OpenTelemetry Semantic Conventions for gRPC</a>
 */
@Incubating
public final class OpenTelemetryGrpcServerObservationConvention implements GrpcServerObservationConvention {

    public static final String METRIC_NAME = "rpc.server.call.duration";

    @Override
    public String getName() {
        return METRIC_NAME;
    }

    @Override
    public String getContextualName(GrpcServerObservationContext context) {
        return GrpcAttributes.spanName(context.getFullMethodName());
    }

    @Override
    public KeyValues getLowCardinalityKeyValues(GrpcServerObservationContext context) {
        KeyValues keyValues = KeyValues.of(GrpcAttributes.rpcSystemName(), GrpcAttributes.rpcMethod(context.getFullMethodName()))
                .and(GrpcAttributes.rpcType(context.getMethodType()));
        Status.Code statusCode = context.getStatusCode();
        if (statusCode != null) {
            keyValues = keyValues.and(GrpcAttributes.rpcStatusCode(statusCode), errorType(statusCode));
        }
        return keyValues;
    }

    @Override
    public KeyValues getHighCardinalityKeyValues(GrpcServerObservationContext context) {
        KeyValues keyValues = KeyValues.empty();
        if (context.getPeerName() != null) {
            keyValues = keyValues.and(ServerAttributes.SERVER_ADDRESS.getKey(), context.getPeerName());
            // Micrometer reports -1 when the authority has no port, such as for the dns:///example.com target.
            if (context.getPeerPort() != null && context.getPeerPort() > 0) {
                keyValues = keyValues.and(ServerAttributes.SERVER_PORT.getKey(), String.valueOf(context.getPeerPort()));
            }
        }
        return keyValues;
    }

    /**
     * Returns the status code when the server considers it an error, and {@code none} otherwise, so that
     * the error type of the exception a call answered with a status such as {@code NOT_FOUND} carries
     * is not recorded.
     */
    private static KeyValue errorType(Status.Code statusCode) {
        return GrpcStatusCodes.isServerError(statusCode)
                ? KeyValue.of(ErrorAttributes.ERROR_TYPE.getKey(), statusCode.name())
                : KeyValue.of(ErrorAttributes.ERROR_TYPE.getKey(), KeyValue.NONE_VALUE);
    }

}
