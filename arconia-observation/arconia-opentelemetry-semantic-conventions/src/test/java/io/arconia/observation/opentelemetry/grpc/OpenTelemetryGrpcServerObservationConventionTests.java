package io.arconia.observation.opentelemetry.grpc;

import io.grpc.MethodDescriptor;
import io.grpc.Status;
import io.micrometer.common.KeyValue;
import io.micrometer.core.instrument.binder.grpc.GrpcServerObservationContext;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryGrpcServerObservationConvention}.
 */
class OpenTelemetryGrpcServerObservationConventionTests {

    private final OpenTelemetryGrpcServerObservationConvention convention = new OpenTelemetryGrpcServerObservationConvention();

    @Test
    void namesMetricAfterConventions() {
        assertThat(convention.getName()).isEqualTo("rpc.server.call.duration");
    }

    @Test
    void namesSpanAfterFullMethod() {
        assertThat(convention.getContextualName(context(Status.Code.OK))).isEqualTo("com.example.Greeter/SayHello");
    }

    @Test
    void recordsAttributesOfSuccessfulCall() {
        assertThat(convention.getLowCardinalityKeyValues(context(Status.Code.OK))).containsExactlyInAnyOrder(
                KeyValue.of("rpc.system.name", "grpc"),
                KeyValue.of("rpc.method", "com.example.Greeter/SayHello"),
                KeyValue.of("rpc.type", "UNARY"),
                KeyValue.of("rpc.status_code", "OK"),
                KeyValue.of("error.type", KeyValue.NONE_VALUE));
    }

    @Test
    void recordsServerAddressOnSpansOnly() {
        GrpcServerObservationContext context = context(Status.Code.OK);

        assertThat(convention.getLowCardinalityKeyValues(context)).extracting(KeyValue::getKey)
                .doesNotContain("server.address", "server.port");
        assertThat(convention.getHighCardinalityKeyValues(context)).containsExactlyInAnyOrder(
                KeyValue.of("server.address", "greeter.example.com"),
                KeyValue.of("server.port", "50051"));
    }

    @Test
    void recordsNoServerPortWhenTheAuthorityHasNone() {
        // Clients often send an :authority without a port, for which Micrometer reports -1.
        GrpcServerObservationContext context = context(Status.Code.OK);
        context.setPeerPort(-1);

        assertThat(convention.getHighCardinalityKeyValues(context))
                .containsExactly(KeyValue.of("server.address", "greeter.example.com"));
    }

    @ParameterizedTest
    @EnumSource(value = Status.Code.class, names = { "UNKNOWN", "DEADLINE_EXCEEDED", "UNIMPLEMENTED", "INTERNAL", "UNAVAILABLE", "DATA_LOSS" })
    void recordsStatusCodeAsErrorTypeForServerErrors(Status.Code statusCode) {
        assertThat(convention.getLowCardinalityKeyValues(context(statusCode)))
                .contains(KeyValue.of("error.type", statusCode.name()));
    }

    @ParameterizedTest
    @EnumSource(value = Status.Code.class, names = { "CANCELLED", "INVALID_ARGUMENT", "NOT_FOUND", "ALREADY_EXISTS",
            "PERMISSION_DENIED", "RESOURCE_EXHAUSTED", "FAILED_PRECONDITION", "ABORTED", "OUT_OF_RANGE", "UNAUTHENTICATED" })
    void recordsNoErrorTypeForOtherStatusCodes(Status.Code statusCode) {
        assertThat(convention.getLowCardinalityKeyValues(context(statusCode)))
                .contains(KeyValue.of("rpc.status_code", statusCode.name()), KeyValue.of("error.type", KeyValue.NONE_VALUE));
    }

    static GrpcServerObservationContext context(Status.Code statusCode) {
        GrpcServerObservationContext context = new GrpcServerObservationContext((carrier, key) -> null);
        context.setFullMethodName("com.example.Greeter/SayHello");
        context.setServiceName("com.example.Greeter");
        context.setMethodName("SayHello");
        context.setMethodType(MethodDescriptor.MethodType.UNARY);
        context.setPeerName("greeter.example.com");
        context.setPeerPort(50051);
        if (statusCode != null) {
            context.setStatusCode(statusCode);
        }
        return context;
    }

}
