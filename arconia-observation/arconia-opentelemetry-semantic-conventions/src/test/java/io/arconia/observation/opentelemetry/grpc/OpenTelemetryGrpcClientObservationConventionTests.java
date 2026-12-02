package io.arconia.observation.opentelemetry.grpc;

import io.grpc.MethodDescriptor;
import io.grpc.Status;
import io.micrometer.common.KeyValue;
import io.micrometer.core.instrument.binder.grpc.GrpcClientObservationContext;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryGrpcClientObservationConvention}.
 */
class OpenTelemetryGrpcClientObservationConventionTests {

    private final OpenTelemetryGrpcClientObservationConvention convention = new OpenTelemetryGrpcClientObservationConvention();

    @Test
    void namesMetricAfterConventions() {
        assertThat(convention.getName()).isEqualTo("rpc.client.call.duration");
    }

    @Test
    void namesSpanAfterFullMethod() {
        assertThat(convention.getContextualName(context(Status.Code.OK))).isEqualTo("com.example.Greeter/SayHello");
    }

    @Test
    void namesSpanAfterSystemWhenMethodUnknown() {
        GrpcClientObservationContext context = new GrpcClientObservationContext((carrier, key, value) -> {});

        assertThat(convention.getContextualName(context)).isEqualTo("grpc");
        assertThat(convention.getLowCardinalityKeyValues(context)).contains(KeyValue.of("rpc.method", "_OTHER"));
    }

    @Test
    void recordsAttributesOfSuccessfulCall() {
        assertThat(convention.getLowCardinalityKeyValues(context(Status.Code.OK))).containsExactlyInAnyOrder(
                KeyValue.of("rpc.system.name", "grpc"),
                KeyValue.of("rpc.method", "com.example.Greeter/SayHello"),
                KeyValue.of("rpc.type", "UNARY"),
                KeyValue.of("rpc.status_code", "OK"),
                KeyValue.of("error.type", KeyValue.NONE_VALUE),
                KeyValue.of("server.address", "greeter.example.com"),
                KeyValue.of("server.port", "50051"));
    }

    @Test
    void recordsNoServerPortWhenTheAuthorityHasNone() {
        // Micrometer reports -1 when the authority has no port, such as for the dns:///greeter.example.com target.
        GrpcClientObservationContext context = context(Status.Code.OK);
        context.setPeerPort(-1);

        assertThat(convention.getLowCardinalityKeyValues(context))
                .contains(KeyValue.of("server.address", "greeter.example.com"))
                .extracting(KeyValue::getKey)
                .doesNotContain("server.port");
    }

    @Test
    void recordsStatusCodeAsErrorTypeForEveryCodeButOk() {
        assertThat(convention.getLowCardinalityKeyValues(context(Status.Code.NOT_FOUND)))
                .contains(KeyValue.of("rpc.status_code", "NOT_FOUND"), KeyValue.of("error.type", "NOT_FOUND"));
    }

    @Test
    void recordsNoStatusCodeWhenCallFailedBeforeStatus() {
        GrpcClientObservationContext context = context(null);

        assertThat(convention.getLowCardinalityKeyValues(context))
                .extracting(KeyValue::getKey)
                .doesNotContain("rpc.status_code", "error.type");
    }

    @Test
    void replacesAttributesOfMicrometer() {
        assertThat(convention.getLowCardinalityKeyValues(context(Status.Code.OK)))
                .extracting(KeyValue::getKey)
                .doesNotContain("rpc.service", "grpc.status_code", "rpc.error_code", "net.peer.name", "net.peer.port");
    }

    static GrpcClientObservationContext context(Status.Code statusCode) {
        GrpcClientObservationContext context = new GrpcClientObservationContext((carrier, key, value) -> {});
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
