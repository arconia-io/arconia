package io.arconia.observation.opentelemetry.scheduling;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import io.micrometer.common.KeyValue;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.support.DefaultScheduledTaskObservationConvention;
import org.springframework.scheduling.support.ScheduledMethodRunnable;
import org.springframework.scheduling.support.ScheduledTaskObservationContext;
import org.springframework.util.ReflectionUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryScheduledTaskObservationConvention}.
 */
class OpenTelemetryScheduledTaskObservationConventionTests {

    private final OpenTelemetryScheduledTaskObservationConvention convention = new OpenTelemetryScheduledTaskObservationConvention();

    @Nested
    class Attributes {

        @Test
        void recordsCodeFunctionName() {
            ScheduledTaskObservationContext context = context(new Jobs(), "cleanup");

            assertThat(convention.getLowCardinalityKeyValues(context)).contains(KeyValue.of("code.function.name",
                    "io.arconia.observation.opentelemetry.scheduling.OpenTelemetryScheduledTaskObservationConventionTests$Jobs.cleanup"));
        }

        @Test
        void replacesDeprecatedCodeAttributes() {
            ScheduledTaskObservationContext context = context(new Jobs(), "cleanup");

            assertThat(convention.getLowCardinalityKeyValues(context))
                    .extracting(KeyValue::getKey)
                    .doesNotContain("code.function", "code.namespace");
        }

        @Test
        void keepsOutcomeAndException() {
            ScheduledTaskObservationContext context = context(new Jobs(), "cleanup");
            context.setError(new IllegalStateException("boom"));

            assertThat(convention.getLowCardinalityKeyValues(context))
                    .contains(KeyValue.of("outcome", "ERROR"), KeyValue.of("exception", "IllegalStateException"));
        }

        @Test
        void keepsOtherAttributesOfSpringFramework() {
            ScheduledTaskObservationContext context = context(new Jobs(), "cleanup");
            context.setError(new IllegalStateException("boom"));

            List<String> springKeys = new DefaultScheduledTaskObservationConvention().getLowCardinalityKeyValues(context).stream()
                    .map(KeyValue::getKey)
                    .filter(key -> !key.equals("code.function") && !key.equals("code.namespace"))
                    .toList();

            assertThat(convention.getLowCardinalityKeyValues(context))
                    .extracting(KeyValue::getKey)
                    .containsExactlyInAnyOrderElementsOf(Stream.concat(springKeys.stream(), Stream.of("code.function.name")).toList());
        }

        @Test
        void keepsNameOfSpringFramework() {
            assertThat(convention.getName()).isEqualTo("tasks.scheduled.execution");
        }

    }

    @Nested
    class ScheduledTasks {

        @Test
        void appliesAsGlobalConventionToScheduledTasks() {
            List<Observation.Context> stopped = new ArrayList<>();
            ObservationRegistry registry = ObservationRegistry.create();
            registry.observationConfig()
                    .observationConvention(convention)
                    .observationHandler(new CapturingHandler(stopped));
            Method method = ReflectionUtils.findMethod(Jobs.class, "cleanup");

            new ScheduledMethodRunnable(new Jobs(), method, "", () -> registry).run();

            assertThat(stopped).singleElement().satisfies(context -> {
                assertThat(context.getName()).isEqualTo("tasks.scheduled.execution");
                assertThat(context.getLowCardinalityKeyValue("code.function.name")).isNotNull();
                assertThat(context.getLowCardinalityKeyValue("code.function")).isNull();
                assertThat(context.getLowCardinalityKeyValue("code.namespace")).isNull();
            });
        }

    }

    @Test
    void supportsOnlyScheduledTaskContexts() {
        assertThat(convention.supportsContext(context(new Jobs(), "cleanup"))).isTrue();
        assertThat(convention.supportsContext(new Observation.Context())).isFalse();
    }

    private static ScheduledTaskObservationContext context(Object target, String methodName) {
        Method method = ReflectionUtils.findMethod(target.getClass(), methodName);
        return new ScheduledTaskObservationContext(target, method);
    }

    static class Jobs {

        void cleanup() {
        }

    }

    record CapturingHandler(List<Observation.Context> stopped) implements ObservationHandler<Observation.Context> {

        @Override
        public void onStop(Observation.Context context) {
            stopped.add(context);
        }

        @Override
        public boolean supportsContext(Observation.Context context) {
            return true;
        }

    }

}
