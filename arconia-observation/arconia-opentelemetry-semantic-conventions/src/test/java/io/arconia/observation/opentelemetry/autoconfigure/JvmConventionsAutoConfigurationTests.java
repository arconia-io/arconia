package io.arconia.observation.opentelemetry.autoconfigure;

import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.opentelemetry.semconv.JvmAttributes;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.export.simple.SimpleMetricsExportAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.jvm.JvmMetricsAutoConfiguration;
import org.springframework.boot.micrometer.metrics.autoconfigure.system.SystemMetricsAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.observation.opentelemetry.instrumentation.jvm.OpenTelemetryJvmMemoryMeterFilter;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link JvmConventionsAutoConfiguration}.
 */
class JvmConventionsAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(JvmConventionsAutoConfiguration.class))
            .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
            .withPropertyValues("management.observations.conventions=open-telemetry");

    private final ApplicationContextRunner springBootContextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MetricsAutoConfiguration.class,
                    SimpleMetricsExportAutoConfiguration.class, CompositeMeterRegistryAutoConfiguration.class,
                    JvmConventionsAutoConfiguration.class, JvmMetricsAutoConfiguration.class,
                    SystemMetricsAutoConfiguration.class))
            .withPropertyValues("management.observations.conventions=open-telemetry");

    @Nested
    class Activation {

        @Test
        void activatesWithOpenTelemetryConventions() {
            contextRunner.run(context ->
                    assertThat(context).hasSingleBean(OpenTelemetryJvmMemoryMeterFilter.class));
        }

        @Test
        void doesNotActivateWithMicrometerConventions() {
            contextRunner
                    .withPropertyValues("management.observations.conventions=micrometer")
                    .run(context -> assertThat(context).doesNotHaveBean(OpenTelemetryJvmMemoryMeterFilter.class));
        }

        @Test
        void doesNotActivateWithoutConventionsProperty() {
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(JvmConventionsAutoConfiguration.class))
                    .withBean(MeterRegistry.class, SimpleMeterRegistry::new)
                    .run(context -> assertThat(context).doesNotHaveBean(OpenTelemetryJvmMemoryMeterFilter.class));
        }

        @Test
        void doesNotActivateWithoutMeterRegistry() {
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(JvmConventionsAutoConfiguration.class))
                    .withPropertyValues("management.observations.conventions=open-telemetry")
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context).doesNotHaveBean(OpenTelemetryJvmMemoryMeterFilter.class);
                    });
        }

    }

    @Nested
    class SpringBootJvmMetrics {

        @Test
        void registersJvmMetricsWithOpenTelemetryConventions() {
            springBootContextRunner.run(context -> {
                MeterRegistry meterRegistry = context.getBean(MeterRegistry.class);
                assertThat(meterRegistry.find("jvm.memory.used").gauges()).isNotEmpty();
                assertThat(meterRegistry.find("jvm.memory.limit").gauges()).isNotEmpty();
                assertThat(meterRegistry.find("jvm.memory.max").gauges()).isEmpty();
                assertThat(meterRegistry.find("jvm.thread.count").gauge()).isNotNull();
                assertThat(meterRegistry.find("jvm.threads.live").gauge()).isNull();
                assertThat(meterRegistry.find("jvm.class.loaded").functionCounter()).isNotNull();
                assertThat(meterRegistry.find("jvm.cpu.time").functionCounter()).isNotNull();
            });
        }

        @Test
        void registersMemoryUsedAfterLastGcOnlyWithOpenTelemetryAttributes() {
            springBootContextRunner.run(context -> {
                MeterRegistry meterRegistry = context.getBean(MeterRegistry.class);
                assertThat(meterRegistry.find("jvm.memory.used_after_last_gc").meters())
                        .isNotEmpty()
                        .map(Meter::getId)
                        .allSatisfy(id -> {
                            assertThat(id.getTag(JvmAttributes.JVM_MEMORY_POOL_NAME.getKey())).isNotNull();
                            assertThat(id.getTag(JvmAttributes.JVM_MEMORY_TYPE.getKey()))
                                    .isIn(JvmAttributes.JvmMemoryTypeValues.HEAP, JvmAttributes.JvmMemoryTypeValues.NON_HEAP);
                            assertThat(id.getTag("id")).isNull();
                            assertThat(id.getTag("area")).isNull();
                        });
            });
        }

        @Test
        void keepsMicrometerJvmMetricsWithMicrometerConventions() {
            springBootContextRunner
                    .withPropertyValues("management.observations.conventions=micrometer")
                    .run(context -> {
                        MeterRegistry meterRegistry = context.getBean(MeterRegistry.class);
                        assertThat(meterRegistry.find("jvm.memory.used").tagKeys("area").gauges()).isNotEmpty();
                        assertThat(meterRegistry.find("jvm.threads.live").gauge()).isNotNull();
                        assertThat(meterRegistry.find("jvm.thread.count").gauge()).isNull();
                    });
        }

    }

}
