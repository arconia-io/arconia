package io.arconia.openfeature.autoconfigure.observation;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.Hook;
import dev.openfeature.sdk.HookContext;
import dev.openfeature.sdk.ImmutableContext;
import dev.openfeature.sdk.ImmutableMetadata;
import dev.openfeature.sdk.NoOpProvider;
import dev.openfeature.sdk.ProviderEvaluation;

import io.micrometer.common.KeyValues;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.observation.tck.TestObservationRegistry;
import io.micrometer.observation.tck.TestObservationRegistryAssert;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.openfeature.TestFeatureProvider;
import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.observation.FeatureFlagEvaluationObservationContext;
import io.arconia.openfeature.observation.FeatureFlagEvaluationObservationConvention;
import io.arconia.openfeature.observation.ObservationHook;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenFeatureObservationAutoConfiguration} and {@link ObservationHook}.
 */
class OpenFeatureObservationAutoConfigurationTests {

    private final TestObservationRegistry observationRegistry = TestObservationRegistry.create();

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenFeatureObservationAutoConfiguration.class, OpenFeatureAutoConfiguration.class))
            .withBean(ObservationRegistry.class, () -> observationRegistry)
            .withBean(FeatureProvider.class, () -> new TestFeatureProvider("test").flag("feature", true).flag("text", "Hello"));

    @Test
    void whenNoObservationRegistryThenHookIsNotConfigured() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(OpenFeatureObservationAutoConfiguration.class, OpenFeatureAutoConfiguration.class))
                .run(context -> assertThat(context).doesNotHaveBean(ObservationHook.class));
    }

    @Test
    void whenMicrometerMissingThenHookIsNotConfigured() {
        contextRunner.withClassLoader(new FilteredClassLoader(ObservationRegistry.class)).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean("openFeatureObservationHook");
        });
    }

    @Test
    void whenObservationsDisabledThenHookIsNotConfigured() {
        contextRunner.withPropertyValues("arconia.openfeature.observations.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(ObservationHook.class));
    }

    @Test
    void whenFlagEvaluatedThenTheObservationIsInScopeForTheOtherHooks() {
        AtomicReference<Observation> current = new AtomicReference<>();
        contextRunner.withBean(Hook.class, () -> new Hook<>() {
                    @Override
                    public Optional<EvaluationContext> before(HookContext<Object> hookContext, Map<String, Object> hints) {
                        current.set(observationRegistry.getCurrentObservation());
                        return Optional.empty();
                    }
                })
                .run(context -> {
                    context.getBean(Client.class).getBooleanValue("feature", false);
                    assertThat(current.get()).isNotNull();
                    assertThat(current.get().getContext().getName()).isEqualTo("feature_flag.evaluation");
                    assertThat(observationRegistry.getCurrentObservation()).isNull();
                });
    }

    @Test
    void whenFlagEvaluatedThenObservationIsRecorded() {
        contextRunner.run(context -> {
            context.getBean(Client.class).getBooleanValue("feature", false);
            TestObservationRegistryAssert.assertThat(observationRegistry)
                    .hasNumberOfObservationsEqualTo(1)
                    .hasObservationWithNameEqualTo("feature_flag.evaluation")
                    .that()
                    .hasBeenStarted()
                    .hasBeenStopped()
                    .hasContextualNameEqualTo("feature_flag.evaluation feature")
                    .hasLowCardinalityKeyValue("feature_flag.key", "feature")
                    .hasLowCardinalityKeyValue("feature_flag.provider.name", "test")
                    .hasLowCardinalityKeyValue("feature_flag.result.reason", "static")
                    .hasLowCardinalityKeyValue("error.type", "none")
                    .hasHighCardinalityKeyValue("feature_flag.result.value", "true")
                    .doesNotHaveHighCardinalityKeyValueWithKey("feature_flag.result.variant")
                    .doesNotHaveHighCardinalityKeyValueWithKey("feature_flag.error.message")
                    .doesNotHaveHighCardinalityKeyValueWithKey("feature_flag.context.id");
        });
    }

    @Test
    void whenTargetingKeySetThenContextIdIsOnlyRecordedOnRequest() {
        contextRunner.run(context -> {
            context.getBean(Client.class).getBooleanValue("feature", false, new ImmutableContext("user-1"));
            TestObservationRegistryAssert.assertThat(observationRegistry)
                    .hasObservationWithNameEqualTo("feature_flag.evaluation")
                    .that()
                    .doesNotHaveHighCardinalityKeyValueWithKey("feature_flag.context.id");
        });
        observationRegistry.clear();
        contextRunner.withPropertyValues("arconia.openfeature.observations.context-id.enabled=true").run(context -> {
            context.getBean(Client.class).getBooleanValue("feature", false, new ImmutableContext("user-1"));
            TestObservationRegistryAssert.assertThat(observationRegistry)
                    .hasObservationWithNameEqualTo("feature_flag.evaluation")
                    .that()
                    .hasHighCardinalityKeyValue("feature_flag.context.id", "user-1");
        });
    }

    @Test
    void whenProviderSuppliesVariantAndMetadataThenTheyAreRecordedInsteadOfTheValue() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(OpenFeatureObservationAutoConfiguration.class, OpenFeatureAutoConfiguration.class))
                .withBean(ObservationRegistry.class, () -> observationRegistry)
                .withBean(FeatureProvider.class, VariantProvider::new)
                .withPropertyValues("arconia.openfeature.observations.context-id.enabled=true")
                .run(context -> {
                    context.getBean(Client.class).getBooleanValue("feature", false, new ImmutableContext("user-1"));
                    TestObservationRegistryAssert.assertThat(observationRegistry)
                            .hasObservationWithNameEqualTo("feature_flag.evaluation")
                            .that()
                            .hasLowCardinalityKeyValue("feature_flag.result.reason", "targeting_match")
                            .hasHighCardinalityKeyValue("feature_flag.result.variant", "on")
                            .doesNotHaveHighCardinalityKeyValueWithKey("feature_flag.result.value")
                            .hasHighCardinalityKeyValue("feature_flag.context.id", "context-7")
                            .hasHighCardinalityKeyValue("feature_flag.set.id", "project-1")
                            .hasHighCardinalityKeyValue("feature_flag.version", "42");
                });
    }

    @Test
    void whenTextFlagEvaluatedThenItsValueIsNotRecorded() {
        contextRunner.run(context -> {
            context.getBean(Client.class).getStringValue("text", "default");
            TestObservationRegistryAssert.assertThat(observationRegistry)
                    .hasObservationWithNameEqualTo("feature_flag.evaluation")
                    .that()
                    .doesNotHaveHighCardinalityKeyValueWithKey("feature_flag.result.value");
        });
    }

    @Test
    void whenEvaluationFailsThenErrorIsRecorded() {
        contextRunner.run(context -> {
            assertThat(context.getBean(Client.class).getBooleanValue("unknown", true)).isTrue();
            TestObservationRegistryAssert.assertThat(observationRegistry)
                    .hasObservationWithNameEqualTo("feature_flag.evaluation")
                    .that()
                    .hasBeenStopped()
                    .hasError()
                    .hasLowCardinalityKeyValue("feature_flag.key", "unknown")
                    .hasLowCardinalityKeyValue("feature_flag.result.reason", "error")
                    .hasLowCardinalityKeyValue("error.type", "flag_not_found")
                    .hasHighCardinalityKeyValue("feature_flag.error.message", "Flag 'unknown' is not defined");
        });
    }

    @Test
    void whenNoProviderThenProviderNameIsStillRecorded() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(OpenFeatureObservationAutoConfiguration.class, OpenFeatureAutoConfiguration.class))
                .withBean(ObservationRegistry.class, () -> observationRegistry)
                .run(context -> {
                    context.getBean(Client.class).getBooleanValue("feature", false);
                    TestObservationRegistryAssert.assertThat(observationRegistry)
                            .hasObservationWithNameEqualTo("feature_flag.evaluation")
                            .that()
                            .hasBeenStopped()
                            .hasLowCardinalityKeyValueWithKey("feature_flag.provider.name")
                            .hasLowCardinalityKeyValue("error.type", "provider_not_ready");
                });
    }

    @Test
    void whenCustomConventionDefinedThenItIsUsed() {
        contextRunner.withBean(FeatureFlagEvaluationObservationConvention.class, CustomConvention::new).run(context -> {
            context.getBean(Client.class).getBooleanValue("feature", false);
            TestObservationRegistryAssert.assertThat(observationRegistry)
                    .hasObservationWithNameEqualTo("custom.evaluation")
                    .that()
                    .hasLowCardinalityKeyValue("flag", "feature");
        });
    }

    @Test
    void whenCustomHookDefinedThenDefaultBacksOff() {
        var custom = new ObservationHook(ObservationRegistry.NOOP);
        contextRunner.withBean("customHook", ObservationHook.class, () -> custom)
                .run(context -> assertThat(context.getBean(ObservationHook.class)).isSameAs(custom));
    }

    static class VariantProvider extends NoOpProvider {

        @Override
        public ProviderEvaluation<Boolean> getBooleanEvaluation(String key, Boolean defaultValue, EvaluationContext context) {
            return ProviderEvaluation.<Boolean>builder()
                    .value(true)
                    .variant("on")
                    .reason("TARGETING_MATCH")
                    .flagMetadata(ImmutableMetadata.builder()
                            .addString("contextId", "context-7")
                            .addString("flagSetId", "project-1")
                            .addInteger("version", 42)
                            .build())
                    .build();
        }

    }

    static class CustomConvention implements FeatureFlagEvaluationObservationConvention {

        @Override
        public String getName() {
            return "custom.evaluation";
        }

        @Override
        public KeyValues getLowCardinalityKeyValues(FeatureFlagEvaluationObservationContext context) {
            return KeyValues.of(Map.of("flag", context.getFlagKey()).entrySet(), Map.Entry::getKey, Map.Entry::getValue);
        }

    }

}
