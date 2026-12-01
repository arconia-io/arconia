package io.arconia.observation.opentelemetry.autoconfigure;

import io.grpc.Status;
import io.micrometer.core.instrument.binder.grpc.GrpcClientObservationConvention;
import io.micrometer.core.instrument.binder.grpc.GrpcServerObservationConvention;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.micrometer.observation.autoconfigure.condition.ConditionalOnSemanticConventions;
import org.springframework.boot.micrometer.observation.autoconfigure.condition.SemanticConventions;
import org.springframework.context.annotation.Bean;

import io.arconia.observation.opentelemetry.grpc.OpenTelemetryGrpcClientObservationConvention;
import io.arconia.observation.opentelemetry.grpc.OpenTelemetryGrpcServerObservationConvention;
import io.arconia.observation.opentelemetry.grpc.OpenTelemetryGrpcSpanStatusObservationHandler;

/**
 * Auto-configuration for OpenTelemetry Semantic Conventions for gRPC.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/rpc/grpc/">OpenTelemetry Semantic Conventions for gRPC</a>
 */
@AutoConfiguration
@ConditionalOnClass({ Status.class, GrpcClientObservationConvention.class })
@ConditionalOnSemanticConventions(SemanticConventions.OPEN_TELEMETRY)
public final class GrpcConventionsAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(GrpcClientObservationConvention.class)
    OpenTelemetryGrpcClientObservationConvention openTelemetryGrpcClientObservationConvention() {
        return new OpenTelemetryGrpcClientObservationConvention();
    }

    @Bean
    @ConditionalOnMissingBean(GrpcServerObservationConvention.class)
    OpenTelemetryGrpcServerObservationConvention openTelemetryGrpcServerObservationConvention() {
        return new OpenTelemetryGrpcServerObservationConvention();
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnClass(name = "io.micrometer.tracing.otel.bridge.OtelSpan")
    OpenTelemetryGrpcSpanStatusObservationHandler openTelemetryGrpcSpanStatusObservationHandler() {
        return new OpenTelemetryGrpcSpanStatusObservationHandler();
    }

}
