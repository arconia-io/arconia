package io.arconia.multitenancy.core.openfeature;

import java.util.concurrent.atomic.AtomicReference;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.MutableContext;
import dev.openfeature.sdk.NoOpProvider;
import dev.openfeature.sdk.ProviderEvaluation;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.multitenancy.core.autoconfigure.MultitenancyCoreAutoConfiguration;
import io.arconia.multitenancy.core.context.TenantContext;
import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.context.EvaluationContextContributor;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link TenantEvaluationContextContributor}.
 */
class TenantEvaluationContextContributorTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MultitenancyCoreAutoConfiguration.class, OpenFeatureAutoConfiguration.class));

    @Test
    void whenTenantBoundThenItsIdentifierIsContributed() {
        var context = new MutableContext();
        TenantContext.where("acme").run(() -> new TenantEvaluationContextContributor().contribute(context));
        assertThat(context.getValue("tenantId").asString()).isEqualTo("acme");
    }

    @Test
    void whenNoTenantBoundThenNothingIsContributed() {
        var context = new MutableContext();
        new TenantEvaluationContextContributor().contribute(context);
        assertThat(context.isEmpty()).isTrue();
    }

    @Test
    void whenOpenFeatureAvailableThenTheTenantReachesTheProvider() {
        var provider = new RecordingProvider();
        contextRunner.withBean(FeatureProvider.class, () -> provider).run(context -> {
            Client client = context.getBean(Client.class);
            TenantContext.where("acme").run(() -> client.getBooleanValue("reporting", false));
            EvaluationContext evaluationContext = provider.lastContext.get();
            assertThat(evaluationContext).isNotNull();
            assertThat(evaluationContext.getValue("tenantId").asString()).isEqualTo("acme");
        });
    }

    @Test
    void whenOpenFeatureMissingThenContributorIsNotConfigured() {
        new ApplicationContextRunner().withConfiguration(AutoConfigurations.of(MultitenancyCoreAutoConfiguration.class))
                .withClassLoader(new FilteredClassLoader(EvaluationContextContributor.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean("tenantEvaluationContextContributor");
                });
    }

    static class RecordingProvider extends NoOpProvider {

        final AtomicReference<EvaluationContext> lastContext = new AtomicReference<>();

        @Override
        public ProviderEvaluation<Boolean> getBooleanEvaluation(String key, Boolean defaultValue, EvaluationContext context) {
            lastContext.set(context);
            return super.getBooleanEvaluation(key, defaultValue, context);
        }

    }

}
