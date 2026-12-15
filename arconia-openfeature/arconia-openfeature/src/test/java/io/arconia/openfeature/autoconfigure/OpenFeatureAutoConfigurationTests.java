package io.arconia.openfeature.autoconfigure;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.ErrorCode;
import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.FlagEvaluationDetails;
import dev.openfeature.sdk.Hook;
import dev.openfeature.sdk.HookContext;
import dev.openfeature.sdk.ImmutableContext;
import dev.openfeature.sdk.NoOpProvider;
import dev.openfeature.sdk.OpenFeatureAPI;
import dev.openfeature.sdk.ProviderState;
import dev.openfeature.sdk.Value;
import dev.openfeature.sdk.exceptions.GeneralError;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.info.BuildProperties;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;

import io.arconia.openfeature.OpenFeatureApiCustomizer;
import io.arconia.openfeature.OpenFeatureClientCustomizer;
import io.arconia.openfeature.TestFeatureProvider;
import io.arconia.openfeature.context.EvaluationContextContributor;
import io.arconia.openfeature.provider.CompositeFeatureProvider;
import io.arconia.openfeature.provider.FeatureProviderSelectionException;
import io.arconia.openfeature.web.FeatureNotAvailableExceptionHandler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Unit tests for {@link OpenFeatureAutoConfiguration}.
 */
@ExtendWith(OutputCaptureExtension.class)
class OpenFeatureAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenFeatureAutoConfiguration.class));

    @Test
    void whenDefaultsThenApiAndClientAreConfigured() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(OpenFeatureAPI.class);
            assertThat(context).hasSingleBean(Client.class);
            assertThat(context.getBean(OpenFeatureAPI.class)).isNotSameAs(OpenFeatureAPI.getInstance());
        });
    }

    @Test
    void whenSdkMissingThenNothingIsConfigured() {
        contextRunner.withClassLoader(new FilteredClassLoader(OpenFeatureAPI.class))
                .run(context -> assertThat(context).doesNotHaveBean(Client.class));
    }

    @Test
    void whenWebApplicationThenFeatureNotAvailableHandlerIsConfigured() {
        contextRunner.run(context -> assertThat(context).doesNotHaveBean(FeatureNotAvailableExceptionHandler.class));
        new WebApplicationContextRunner().withConfiguration(AutoConfigurations.of(OpenFeatureAutoConfiguration.class))
                .run(context -> assertThat(context).hasSingleBean(FeatureNotAvailableExceptionHandler.class));
    }

    @Test
    void whenNoProviderThenFlagsEvaluateToDefaults() {
        contextRunner.run(context -> {
            assertThat(context.getBean(OpenFeatureAPI.class).getProvider()).isInstanceOf(NoOpProvider.class);
            assertThat(context.getBean(Client.class).getBooleanValue("feature", true)).isTrue();
        });
    }

    @Test
    void whenSingleProviderThenItIsRegisteredAndReady() {
        contextRunner.withBean("first", FeatureProvider.class, () -> new TestFeatureProvider("first").flag("feature", true))
                .run(context -> {
                    Client client = context.getBean(Client.class);
                    assertThat(client.getProviderState()).isEqualTo(ProviderState.READY);
                    assertThat(client.getBooleanValue("feature", false)).isTrue();
                });
    }

    @Test
    void whenSeveralProvidersAndNoneSelectedThenStartupFails() {
        contextRunner.withUserConfiguration(TwoProvidersConfiguration.class).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause().isInstanceOf(FeatureProviderSelectionException.class);
        });
    }

    @Test
    void whenSeveralProvidersAndOneSelectedThenItIsRegistered() {
        contextRunner.withUserConfiguration(TwoProvidersConfiguration.class)
                .withPropertyValues("arconia.openfeature.provider=second")
                .run(context -> {
                    assertThat(context.getBean(OpenFeatureAPI.class).getProvider()).isSameAs(context.getBean("second"));
                    assertThat(context.getBean(Client.class).getStringValue("shared", "default")).isEqualTo("from-second");
                });
    }

    @Test
    void whenSeveralProvidersSelectedThenTheyAreChainedInOrder() {
        contextRunner.withUserConfiguration(TwoProvidersConfiguration.class)
                .withPropertyValues("arconia.openfeature.provider=second,first")
                .run(context -> {
                    assertThat(context.getBean(OpenFeatureAPI.class).getProvider())
                            .isInstanceOfSatisfying(CompositeFeatureProvider.class,
                                    composite -> assertThat(composite.getProviderNames()).containsExactly("second", "first"));
                    Client client = context.getBean(Client.class);
                    assertThat(client.getStringValue("shared", "default")).isEqualTo("from-second");
                    assertThat(client.getBooleanValue("only-first", false)).isTrue();
                });
    }

    @Test
    void whenSelectedProviderNotAvailableThenStartupFails() {
        contextRunner.withUserConfiguration(TwoProvidersConfiguration.class)
                .withPropertyValues("arconia.openfeature.provider=other")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause()
                            .hasMessage("The selected OpenFeature provider 'other' is not available");
                });
    }

    @Test
    void whenProviderFailsToInitializeThenStartupContinues() {
        contextRunner.withBean(FeatureProvider.class, () -> new TestFeatureProvider("first").failingWith(new GeneralError("not reachable")))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    Client client = context.getBean(Client.class);
                    assertThat(client.getProviderState()).isEqualTo(ProviderState.ERROR);
                    assertThat(client.getBooleanValue("feature", true)).isTrue();
                });
    }

    @Test
    void whenProviderFailsToInitializeAndFailFastThenStartupFailsAndTheApiIsShutDown() {
        var provider = new TestFeatureProvider("first").failingWith(new GeneralError("not reachable"));
        contextRunner.withBean(FeatureProvider.class, () -> provider)
                .withPropertyValues("arconia.openfeature.startup=fail-fast")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(GeneralError.class)
                            .hasStackTraceContaining("OpenFeature provider 'first' failed to initialize: not reachable");
                    assertThat(provider.getShutdowns()).isEqualTo(1);
                });
    }

    @Test
    void whenChainedProviderFailsToInitializeAndFailFastThenStartupFails() {
        contextRunner.withBean("first", FeatureProvider.class, () -> new TestFeatureProvider("first").failingWith(new GeneralError("not reachable")))
                .withBean("second", FeatureProvider.class, () -> new TestFeatureProvider("second"))
                .withPropertyValues("arconia.openfeature.provider=first,second", "arconia.openfeature.startup=fail-fast")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasStackTraceContaining("IllegalStateException: OpenFeature providers that failed to initialize: 'first' (not reachable)");
                });
    }

    @Test
    void whenChainedProviderFailsToInitializeThenTheLogNamesItOnce(CapturedOutput output) {
        contextRunner.withBean("first", FeatureProvider.class, () -> new TestFeatureProvider("first").failingWith(new GeneralError("not reachable")))
                .withBean("second", FeatureProvider.class, () -> new TestFeatureProvider("second").flag("feature", true))
                .withPropertyValues("arconia.openfeature.provider=first,second")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(Client.class).getBooleanValue("feature", false)).isTrue();
                    assertThat(output).contains("OpenFeature providers that failed to initialize: 'first' (not reachable). The other providers keep serving their flags");
                    assertThat(output).doesNotContain("'second' failed to initialize");
                });
    }

    @Test
    void whenBackgroundStartupWithChainedProvidersThenTheChainBecomesReady() {
        contextRunner.withUserConfiguration(TwoProvidersConfiguration.class)
                .withPropertyValues("arconia.openfeature.provider=second,first", "arconia.openfeature.startup=background")
                .run(context -> {
                    Client client = context.getBean(Client.class);
                    await().untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.READY));
                    assertThat(client.getStringValue("shared", "default")).isEqualTo("from-second");
                    assertThat(client.getBooleanValue("only-first", false)).isTrue();
                });
    }

    @Test
    void whenBackgroundStartupThenProviderBecomesReady() {
        contextRunner.withBean(FeatureProvider.class, () -> new TestFeatureProvider("first").flag("feature", true))
                .withPropertyValues("arconia.openfeature.startup=background")
                .run(context -> {
                    Client client = context.getBean(Client.class);
                    await().untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.READY));
                    assertThat(client.getBooleanValue("feature", false)).isTrue();
                });
    }

    @Test
    void whenApplicationVersionConfiguredThenItIsPartOfEveryEvaluation() {
        var provider = new TestFeatureProvider("first").flag("feature", true);
        contextRunner.withBean(FeatureProvider.class, () -> provider)
                .withBean(BuildProperties.class, () -> buildProperties("1.0.0"))
                .withPropertyValues("spring.application.version=2.4.0")
                .run(context -> {
                    context.getBean(Client.class).getBooleanValue("feature", false);
                    assertThat(lastContext(provider).getValue("applicationVersion").asString()).isEqualTo("2.4.0");
                });
    }

    @Test
    void whenBuildInformationAvailableThenItsVersionIsPartOfEveryEvaluation() {
        var provider = new TestFeatureProvider("first").flag("feature", true);
        contextRunner.withBean(FeatureProvider.class, () -> provider)
                .withBean(BuildProperties.class, () -> buildProperties("1.0.0"))
                .run(context -> {
                    context.getBean(Client.class).getBooleanValue("feature", false);
                    assertThat(lastContext(provider).getValue("applicationVersion").asString()).isEqualTo("1.0.0");
                });
    }

    @Test
    void whenContributorsDefinedThenExplicitDataWinsOverContributedData() {
        var provider = new TestFeatureProvider("first").flag("feature", true);
        contextRunner.withBean(FeatureProvider.class, () -> provider)
                .withBean(EvaluationContextContributor.class, () -> context -> context.add("tenantId", "acme").add("region", "dk"))
                .run(context -> {
                    context.getBean(Client.class).getBooleanValue("feature", false, new ImmutableContext(Map.of("region", new Value("se"))));
                    EvaluationContext evaluationContext = lastContext(provider);
                    assertThat(evaluationContext.getValue("tenantId").asString()).isEqualTo("acme");
                    assertThat(evaluationContext.getValue("region").asString()).isEqualTo("se");
                });
    }

    @Test
    void whenHookBeansDefinedThenTheHighestPrecedenceRunsAroundTheOthers() {
        contextRunner.withUserConfiguration(HooksConfiguration.class)
                .withBean(FeatureProvider.class, () -> new TestFeatureProvider("first").flag("feature", true))
                .run(context -> {
                    context.getBean(Client.class).getBooleanValue("feature", false);
                    assertThat(context.getBean(HooksConfiguration.class).calls).containsExactly("before first", "before second", "finally second", "finally first");
                });
    }

    @Test
    void whenCustomizersDefinedThenTheyAreApplied() {
        List<String> calls = new ArrayList<>();
        contextRunner.withBean(OpenFeatureApiCustomizer.class, () -> api -> calls.add("api"))
                .withBean(OpenFeatureClientCustomizer.class, () -> client -> calls.add("client"))
                .run(context -> {
                    context.getBean(Client.class);
                    assertThat(calls).containsExactly("api", "client");
                });
    }

    @Test
    void whenCustomBeansDefinedThenDefaultsBackOff() {
        OpenFeatureAPI api = OpenFeatureAPI.createIsolated();
        Client client = api.getClient("custom");
        contextRunner.withBean(OpenFeatureAPI.class, () -> api).withBean(Client.class, () -> client).run(context -> {
            assertThat(context.getBean(OpenFeatureAPI.class)).isSameAs(api);
            assertThat(context.getBean(Client.class)).isSameAs(client);
        });
    }

    @Test
    void whenFlagUnknownThenDefaultValueWithFlagNotFound() {
        contextRunner.withBean(FeatureProvider.class, () -> new TestFeatureProvider("first"))
                .run(context -> assertThat(context.getBean(Client.class).getBooleanDetails("unknown", false).getErrorCode())
                        .isEqualTo(ErrorCode.FLAG_NOT_FOUND));
    }

    private static EvaluationContext lastContext(TestFeatureProvider provider) {
        EvaluationContext context = provider.getLastContext();
        assertThat(context).isNotNull();
        return context;
    }

    private static BuildProperties buildProperties(String version) {
        Properties properties = new Properties();
        properties.setProperty("version", version);
        return new BuildProperties(properties);
    }

    @Configuration(proxyBeanMethods = false)
    static class TwoProvidersConfiguration {

        @Bean
        FeatureProvider first() {
            return new TestFeatureProvider("first").flag("shared", "from-first").flag("only-first", true);
        }

        @Bean
        FeatureProvider second() {
            return new TestFeatureProvider("second").flag("shared", "from-second");
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class HooksConfiguration {

        final List<String> calls = new ArrayList<>();

        @Bean
        @Order(2)
        Hook<Object> secondHook() {
            return recordingHook("second");
        }

        @Bean
        @Order(1)
        Hook<Object> firstHook() {
            return recordingHook("first");
        }

        private Hook<Object> recordingHook(String name) {
            return new Hook<>() {
                @Override
                public Optional<EvaluationContext> before(HookContext<Object> context, Map<String, Object> hints) {
                    calls.add("before " + name);
                    return Optional.empty();
                }

                @Override
                public void finallyAfter(HookContext<Object> context, FlagEvaluationDetails<Object> details, Map<String, Object> hints) {
                    calls.add("finally " + name);
                }
            };
        }

    }

}
