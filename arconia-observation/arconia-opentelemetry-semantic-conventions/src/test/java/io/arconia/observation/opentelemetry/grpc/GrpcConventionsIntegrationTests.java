package io.arconia.observation.opentelemetry.grpc;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import io.grpc.CallOptions;
import io.grpc.ManagedChannel;
import io.grpc.MethodDescriptor;
import io.grpc.Server;
import io.grpc.ServerInterceptors;
import io.grpc.ServerServiceDefinition;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.ClientCalls;
import io.grpc.stub.ServerCalls;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.binder.grpc.ObservationGrpcClientInterceptor;
import io.micrometer.core.instrument.binder.grpc.ObservationGrpcServerInterceptor;
import io.micrometer.core.instrument.observation.DefaultMeterObservationHandler;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.ObservationRegistry;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.arconia.observation.opentelemetry.error.OpenTelemetryErrorTypeObservationFilter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * Integration tests for the gRPC conventions with the Micrometer gRPC interceptors, which fill in the observation contexts.
 */
class GrpcConventionsIntegrationTests {

    private static final MethodDescriptor<String, String> SAY_HELLO = MethodDescriptor.<String, String>newBuilder()
            .setType(MethodDescriptor.MethodType.UNARY)
            .setFullMethodName("com.example.Greeter/SayHello")
            .setRequestMarshaller(new StringMarshaller())
            .setResponseMarshaller(new StringMarshaller())
            .build();

    private final MeterRegistry meterRegistry = new SimpleMeterRegistry();

    private final ObservationRegistry observationRegistry = ObservationRegistry.create();

    private Server server;

    private ManagedChannel channel;

    @BeforeEach
    void setUp() throws IOException {
        observationRegistry.observationConfig()
                .observationFilter(new OpenTelemetryErrorTypeObservationFilter())
                .observationHandler(new DefaultMeterObservationHandler(meterRegistry));

        ObservationGrpcServerInterceptor serverInterceptor = new ObservationGrpcServerInterceptor(observationRegistry);
        serverInterceptor.setCustomConvention(new OpenTelemetryGrpcServerObservationConvention());
        ObservationGrpcClientInterceptor clientInterceptor = new ObservationGrpcClientInterceptor(observationRegistry);
        clientInterceptor.setCustomConvention(new OpenTelemetryGrpcClientObservationConvention());

        ServerServiceDefinition service = ServerServiceDefinition.builder("com.example.Greeter")
                .addMethod(SAY_HELLO, ServerCalls.asyncUnaryCall((name, responseObserver) -> {
                    if (name.isEmpty()) {
                        responseObserver.onError(Status.NOT_FOUND.withDescription("No name").asRuntimeException());
                        return;
                    }
                    responseObserver.onNext("Hello " + name);
                    responseObserver.onCompleted();
                }))
                .build();

        String serverName = UUID.randomUUID().toString();
        server = InProcessServerBuilder.forName(serverName)
                .directExecutor()
                .addService(ServerInterceptors.intercept(service, serverInterceptor))
                .build()
                .start();
        channel = InProcessChannelBuilder.forName(serverName)
                .directExecutor()
                .intercept(clientInterceptor)
                .build();
    }

    @AfterEach
    void tearDown() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    @Test
    void recordsSuccessfulCall() {
        assertThat(ClientCalls.blockingUnaryCall(channel, SAY_HELLO, CallOptions.DEFAULT, "Arconia")).isEqualTo("Hello Arconia");

        Timer client = meterRegistry.get("rpc.client.call.duration").timer();
        assertThat(client.getId().getTag("rpc.system.name")).isEqualTo("grpc");
        assertThat(client.getId().getTag("rpc.method")).isEqualTo("com.example.Greeter/SayHello");
        assertThat(client.getId().getTag("rpc.status_code")).isEqualTo("OK");
        assertThat(client.getId().getTag("server.address")).isNotNull();
        assertThat(client.getId().getTag("error.type")).isNull();

        Timer server = meterRegistry.get("rpc.server.call.duration").timer();
        assertThat(server.getId().getTag("rpc.method")).isEqualTo("com.example.Greeter/SayHello");
        assertThat(server.getId().getTag("rpc.status_code")).isEqualTo("OK");
        assertThat(server.getId().getTag("server.address")).isNull();
        assertThat(server.getId().getTag("error.type")).isNull();
    }

    @Test
    void recordsStatusCodeAsErrorTypeOnlyWhereItIsAnError() {
        assertThatExceptionOfType(StatusRuntimeException.class)
                .isThrownBy(() -> ClientCalls.blockingUnaryCall(channel, SAY_HELLO, CallOptions.DEFAULT, ""));

        Timer client = meterRegistry.get("rpc.client.call.duration").timer();
        assertThat(client.getId().getTag("rpc.status_code")).isEqualTo("NOT_FOUND");
        assertThat(client.getId().getTag("error.type")).isEqualTo("NOT_FOUND");

        Timer server = meterRegistry.get("rpc.server.call.duration").timer();
        assertThat(server.getId().getTag("rpc.status_code")).isEqualTo("NOT_FOUND");
        assertThat(server.getId().getTag("error.type")).isNull();
    }

    static final class StringMarshaller implements MethodDescriptor.Marshaller<String> {

        @Override
        public InputStream stream(String value) {
            return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public String parse(InputStream stream) {
            try {
                return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }

    }

}
