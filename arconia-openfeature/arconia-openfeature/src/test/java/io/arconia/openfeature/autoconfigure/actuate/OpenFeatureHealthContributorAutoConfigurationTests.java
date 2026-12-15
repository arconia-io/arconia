package io.arconia.openfeature.autoconfigure.actuate;

import java.util.Map;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.OpenFeatureAPI;
import dev.openfeature.sdk.ProviderState;
import dev.openfeature.sdk.exceptions.GeneralError;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.boot.health.contributor.Status;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.openfeature.TestFeatureProvider;
import io.arconia.openfeature.actuate.OpenFeatureHealthIndicator;
import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenFeatureHealthContributorAutoConfiguration} and {@link OpenFeatureHealthIndicator}.
 */
class OpenFeatureHealthContributorAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenFeatureAutoConfiguration.class, OpenFeatureHealthContributorAutoConfiguration.class));

    @Test
    void whenProviderReadyThenUp() {
        contextRunner.withBean(FeatureProvider.class, () -> new TestFeatureProvider("test")).run(context -> {
            assertThat(context).hasBean("openfeatureHealthIndicator");
            Health health = context.getBean(OpenFeatureHealthIndicator.class).health();
            assertThat(health.getStatus()).isEqualTo(Status.UP);
            assertThat(health.getDetails()).containsEntry("provider", "test").containsEntry("state", "READY").doesNotContainKey("providers");
        });
    }

    @Test
    void whenProviderFailedToInitializeThenDown() {
        contextRunner.withBean(FeatureProvider.class, () -> new TestFeatureProvider("test").failingWith(new GeneralError("not reachable")))
                .run(context -> {
                    Health health = context.getBean(OpenFeatureHealthIndicator.class).health();
                    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
                    assertThat(health.getDetails()).containsEntry("state", "ERROR");
                });
    }

    @Test
    void whenNoProviderThenUnknown() {
        contextRunner.run(context -> {
            Health health = context.getBean(OpenFeatureHealthIndicator.class).health();
            assertThat(health.getStatus()).isEqualTo(Status.UNKNOWN);
            assertThat(health.getDetails()).containsEntry("state", "NOT_READY");
        });
    }

    @Test
    void whenProvidersChainedThenDetailsListTheStateOfEachOne() {
        contextRunner.withBean("first", FeatureProvider.class, () -> new TestFeatureProvider("first").failingWith(new GeneralError("not reachable")))
                .withBean("second", FeatureProvider.class, () -> new TestFeatureProvider("second"))
                .withPropertyValues("arconia.openfeature.provider=first,second")
                .run(context -> {
                    Health health = context.getBean(OpenFeatureHealthIndicator.class).health();
                    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
                    assertThat(health.getDetails()).containsEntry("provider", "composite")
                            .containsEntry("providers", Map.of("first", ProviderState.ERROR, "second", ProviderState.READY));
                });
    }

    @Test
    void whenClientBeanBoundToAnotherProviderThenHealthIsStillAboutTheDefaultOne() {
        contextRunner.withBean("first", FeatureProvider.class, () -> new TestFeatureProvider("first").failingWith(new GeneralError("not reachable")))
                .withBean("second", FeatureProvider.class, () -> new TestFeatureProvider("second"))
                .withBean(Client.class, () -> OpenFeatureAPI.createIsolated().getClient())
                .withPropertyValues("arconia.openfeature.provider=first,second")
                .run(context -> {
                    Health health = context.getBean(OpenFeatureHealthIndicator.class).health();
                    assertThat(health.getStatus()).isEqualTo(Status.DOWN);
                    assertThat(health.getDetails()).containsEntry("provider", "composite").containsEntry("state", "ERROR");
                });
    }

    @Test
    void whenHealthIndicatorDisabledThenNotConfigured() {
        contextRunner.withPropertyValues("management.health.openfeature.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(OpenFeatureHealthIndicator.class));
    }

    @Test
    void whenHealthSupportMissingThenNotConfigured() {
        contextRunner.withClassLoader(new FilteredClassLoader(HealthIndicator.class))
                .run(context -> assertThat(context).doesNotHaveBean("openfeatureHealthIndicator"));
    }

}
