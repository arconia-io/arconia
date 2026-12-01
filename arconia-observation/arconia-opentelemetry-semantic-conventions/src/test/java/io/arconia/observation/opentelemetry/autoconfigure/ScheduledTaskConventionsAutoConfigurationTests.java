package io.arconia.observation.opentelemetry.autoconfigure;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.observation.opentelemetry.scheduling.OpenTelemetryScheduledTaskObservationConvention;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link ScheduledTaskConventionsAutoConfiguration}.
 */
class ScheduledTaskConventionsAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ScheduledTaskConventionsAutoConfiguration.class));

    @Test
    void activatesWithOpenTelemetryConventions() {
        contextRunner
                .withPropertyValues("management.observations.conventions=open-telemetry")
                .run(context -> assertThat(context).hasSingleBean(OpenTelemetryScheduledTaskObservationConvention.class));
    }

    @Test
    void doesNotActivateWithMicrometerConventions() {
        contextRunner
                .withPropertyValues("management.observations.conventions=micrometer")
                .run(context -> assertThat(context).doesNotHaveBean(OpenTelemetryScheduledTaskObservationConvention.class));
    }

    @Test
    void doesNotActivateWithoutConventionsProperty() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(OpenTelemetryScheduledTaskObservationConvention.class));
    }

    @Test
    void customConventionTakesPrecedence() {
        OpenTelemetryScheduledTaskObservationConvention custom = new OpenTelemetryScheduledTaskObservationConvention();
        contextRunner
                .withPropertyValues("management.observations.conventions=open-telemetry")
                .withBean("customConvention", OpenTelemetryScheduledTaskObservationConvention.class, () -> custom)
                .run(context -> assertThat(context).getBean(OpenTelemetryScheduledTaskObservationConvention.class).isSameAs(custom));
    }

}
