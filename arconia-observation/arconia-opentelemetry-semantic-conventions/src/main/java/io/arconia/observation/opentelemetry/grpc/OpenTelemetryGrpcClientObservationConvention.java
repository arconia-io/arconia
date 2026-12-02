package io.arconia.observation.opentelemetry.grpc;

import io.grpc.Status;
import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.micrometer.core.instrument.binder.grpc.GrpcClientObservationContext;
import io.micrometer.core.instrument.binder.grpc.GrpcClientObservationConvention;
import io.opentelemetry.semconv.ErrorAttributes;
import io.opentelemetry.semconv.ServerAttributes;

import io.arconia.core.annotations.Incubating;

/**
 * Convention for the observations of gRPC calls sent by the application, following the stable
 * OpenTelemetry Semantic Conventions for gRPC.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/rpc/grpc/">OpenTelemetry Semantic Conventions for gRPC</a>
 */
@Incubating
public final class OpenTelemetryGrpcClientObservationConvention implements GrpcClientObservationConvention {

    public static final String METRIC_NAME = "rpc.client.call.duration";

    @Override
    public String getName() {
        return METRIC_NAME;
    }

    @Override
    public String getContextualName(GrpcClientObservationContext context) {
        return GrpcAttributes.spanName(context.getFullMethodName());
    }

    @Override
    public KeyValues getLowCardinalityKeyValues(GrpcClientObservationContext context) {
        KeyValues keyValues = KeyValues.of(GrpcAttributes.rpcSystemName(), GrpcAttributes.rpcMethod(context.getFullMethodName()))
                .and(GrpcAttributes.rpcType(context.getMethodType()));
        Status.Code statusCode = context.getStatusCode();
        if (statusCode != null) {
            keyValues = keyValues.and(GrpcAttributes.rpcStatusCode(statusCode), errorType(statusCode));
        }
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
     * Returns the status code when it's an error, and {@code none} otherwise, so that the error type of the
     * exception the call might have ended with is not recorded.
     */
    private static KeyValue errorType(Status.Code statusCode) {
        return GrpcStatusCodes.isClientError(statusCode)
                ? KeyValue.of(ErrorAttributes.ERROR_TYPE.getKey(), statusCode.name())
                : KeyValue.of(ErrorAttributes.ERROR_TYPE.getKey(), KeyValue.NONE_VALUE);
    }

}
