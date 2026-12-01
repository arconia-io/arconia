package io.arconia.observation.opentelemetry.grpc;

import io.grpc.MethodDescriptor;
import io.grpc.Status;
import io.micrometer.common.KeyValue;
import io.micrometer.core.instrument.binder.grpc.GrpcObservationDocumentation;
import io.opentelemetry.semconv.RpcAttributes;

import org.jspecify.annotations.Nullable;

/**
 * Attributes shared by the client and server conventions for gRPC.
 */
final class GrpcAttributes {

    /**
     * The value the conventions define for a method the instrumentation doesn't recognize.
     */
    static final String OTHER = "_OTHER";

    private GrpcAttributes() {}

    /**
     * Returns the span name, which is the fully qualified method, or the RPC system when it's unknown.
     */
    static String spanName(@Nullable String fullMethodName) {
        return fullMethodName != null ? fullMethodName : RpcAttributes.RpcSystemNameValues.GRPC;
    }

    static KeyValue rpcSystemName() {
        return KeyValue.of(RpcAttributes.RPC_SYSTEM_NAME.getKey(), RpcAttributes.RpcSystemNameValues.GRPC);
    }

    /**
     * Returns the fully qualified method, such as {@code com.example.Greeter/SayHello}. The interceptors only
     * observe the methods registered with gRPC, so the method is recognized whenever it's known.
     */
    static KeyValue rpcMethod(@Nullable String fullMethodName) {
        return KeyValue.of(RpcAttributes.RPC_METHOD.getKey(), fullMethodName != null ? fullMethodName : OTHER);
    }

    static KeyValue rpcStatusCode(Status.Code code) {
        return KeyValue.of(RpcAttributes.RPC_STATUS_CODE.getKey(), code.name());
    }

    /**
     * Returns the type of the method, such as {@code UNARY}, recorded by Micrometer. It's kept, since the
     * conventions define no equivalent attribute.
     */
    static KeyValue rpcType(MethodDescriptor.@Nullable MethodType methodType) {
        return GrpcObservationDocumentation.LowCardinalityKeyNames.METHOD_TYPE
                .withValue(methodType != null ? methodType.name() : "UNKNOWN");
    }

}
