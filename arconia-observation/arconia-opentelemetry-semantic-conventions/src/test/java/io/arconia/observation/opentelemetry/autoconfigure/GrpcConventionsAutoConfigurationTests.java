package io.arconia.observation.opentelemetry.autoconfigure;

import io.micrometer.core.instrument.binder.grpc.GrpcClientObservationConvention;
import io.micrometer.core.instrument.binder.grpc.GrpcServerObservationConvention;
import io.micrometer.tracing.otel.bridge.OtelSpan;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.observation.opentelemetry.grpc.OpenTelemetryGrpcClientObservationConvention;
import io.arconia.observation.opentelemetry.grpc.OpenTelemetryGrpcServerObservationConvention;
import io.arconia.observation.opentelemetry.grpc.OpenTelemetryGrpcSpanStatusObservationHandler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link GrpcConventionsAutoConfiguration}.
 */
class GrpcConventionsAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(GrpcConventionsAutoConfiguration.class))
            .withPropertyValues("management.observations.conventions=open-telemetry");

    @Test
    void activatesWithOpenTelemetryConventions() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(OpenTelemetryGrpcClientObservationConvention.class);
            assertThat(context).hasSingleBean(OpenTelemetryGrpcServerObservationConvention.class);
            assertThat(context).hasSingleBean(OpenTelemetryGrpcSpanStatusObservationHandler.class);
        });
    }

    @Test
    void doesNotActivateWithMicrometerConventions() {
        contextRunner
                .withPropertyValues("management.observations.conventions=micrometer")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(GrpcClientObservationConvention.class);
                    assertThat(context).doesNotHaveBean(GrpcServerObservationConvention.class);
                    assertThat(context).doesNotHaveBean(OpenTelemetryGrpcSpanStatusObservationHandler.class);
                });
    }

    @Test
    void doesNotActivateWithoutGrpc() {
        contextRunner
                .withClassLoader(new FilteredClassLoader("io.grpc"))
                .run(context -> assertThat(context).doesNotHaveBean(GrpcClientObservationConvention.class));
    }

    @Test
    void doesNotRegisterSpanStatusHandlerWithoutOpenTelemetryTracingBridge() {
        contextRunner
                .withClassLoader(new FilteredClassLoader(OtelSpan.class))
                .run(context -> {
                    assertThat(context).hasSingleBean(OpenTelemetryGrpcClientObservationConvention.class);
                    assertThat(context).doesNotHaveBean(OpenTelemetryGrpcSpanStatusObservationHandler.class);
                });
    }

    @Test
    void customConventionsTakePrecedence() {
        contextRunner
                .withBean(GrpcClientObservationConvention.class, () -> mock(GrpcClientObservationConvention.class))
                .withBean(GrpcServerObservationConvention.class, () -> mock(GrpcServerObservationConvention.class))
                .run(context -> {
                    assertThat(context).doesNotHaveBean(OpenTelemetryGrpcClientObservationConvention.class);
                    assertThat(context).doesNotHaveBean(OpenTelemetryGrpcServerObservationConvention.class);
                });
    }

}
