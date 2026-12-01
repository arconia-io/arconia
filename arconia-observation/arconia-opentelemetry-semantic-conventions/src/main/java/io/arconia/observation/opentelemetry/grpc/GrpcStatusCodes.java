package io.arconia.observation.opentelemetry.grpc;

import java.util.Set;

import io.grpc.Status;

import org.jspecify.annotations.Nullable;

/**
 * The gRPC status codes that the OpenTelemetry Semantic Conventions consider errors.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/rpc/grpc/">OpenTelemetry Semantic Conventions for gRPC</a>
 */
final class GrpcStatusCodes {

    /**
     * The status codes a server considers errors. The other ones describe a problem with the request.
     */
    private static final Set<Status.Code> SERVER_ERRORS = Set.of(Status.Code.UNKNOWN, Status.Code.DEADLINE_EXCEEDED,
            Status.Code.UNIMPLEMENTED, Status.Code.INTERNAL, Status.Code.UNAVAILABLE, Status.Code.DATA_LOSS);

    private GrpcStatusCodes() {
    }

    /**
     * Whether a client considers the status code an error, as it does for every code except {@code OK}.
     */
    static boolean isClientError(Status.@Nullable Code code) {
        return code != null && code != Status.Code.OK;
    }

    /**
     * Whether a server considers the status code an error.
     */
    static boolean isServerError(Status.@Nullable Code code) {
        return code != null && SERVER_ERRORS.contains(code);
    }

}
