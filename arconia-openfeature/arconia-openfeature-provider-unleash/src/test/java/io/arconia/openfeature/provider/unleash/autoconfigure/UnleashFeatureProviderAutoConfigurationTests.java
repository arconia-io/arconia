package io.arconia.openfeature.provider.unleash.autoconfigure;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.ImmutableContext;
import dev.openfeature.sdk.OpenFeatureAPI;
import dev.openfeature.sdk.ProviderState;
import dev.openfeature.sdk.Value;

import io.getunleash.engine.UnleashEngine;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.context.EvaluationContextContributor;
import io.arconia.openfeature.gate.FeatureGate;
import io.arconia.openfeature.gate.FeatureNotAvailableException;
import io.arconia.openfeature.provider.unleash.UnleashFeatureProvider;
import io.arconia.openfeature.provider.unleash.UnleashStub;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link UnleashFeatureProviderAutoConfiguration}.
 */
class UnleashFeatureProviderAutoConfigurationTests {

    private final UnleashStub unleash = new UnleashStub();

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(UnleashFeatureProviderAutoConfiguration.class, OpenFeatureAutoConfiguration.class,
                    RestClientAutoConfiguration.class))
            .withPropertyValues("arconia.openfeature.unleash.url=" + unleash.getApiUrl());

    @AfterEach
    void close() {
        unleash.close();
    }

    @Test
    void whenDefaultsThenProviderIsRegisteredAndReady() {
        contextRunner.run(context -> {
            assertThat(context.getBean(OpenFeatureAPI.class).getProvider()).isSameAs(context.getBean(UnleashFeatureProvider.class));
            Client client = context.getBean(Client.class);
            assertThat(client.getProviderState()).isEqualTo(ProviderState.READY);
            assertThat(client.getBooleanValue("book-management", false)).isTrue();
            assertThat(unleash.getRequests().getFirst().header("UNLEASH-APPNAME")).isEqualTo("application");
            assertThat(unleash.getRequests().getFirst().header("Authorization")).isNull();
        });
    }

    @Test
    void whenPropertiesDefaultThenTheyPointToALocalUnleash() {
        UnleashProperties properties = new UnleashProperties();
        assertThat(properties.getUrl()).isEqualTo(URI.create("http://localhost:4242/api"));
        assertThat(properties.getConnectTimeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.getReadTimeout()).isEqualTo(Duration.ofSeconds(10));
        assertThat(properties.getFetchInterval()).isEqualTo(Duration.ofSeconds(15));
        assertThat(properties.getGracePeriod()).isEqualTo(Duration.ofMinutes(1));
    }

    @Test
    void whenUnleashDisabledThenProviderIsNotConfigured() {
        contextRunner.withPropertyValues("arconia.openfeature.unleash.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(UnleashFeatureProvider.class));
    }

    @Test
    void whenEngineMissingThenProviderIsNotConfigured() {
        contextRunner.withClassLoader(new FilteredClassLoader(UnleashEngine.class))
                .run(context -> assertThat(context).doesNotHaveBean("unleashFeatureProvider"));
    }

    @Test
    void whenPropertiesSetThenRequestsCarryThem() {
        contextRunner.withPropertyValues(
                "spring.application.name=ignored",
                "arconia.openfeature.unleash.app-name=library",
                "arconia.openfeature.unleash.instance-id=instance-7",
                "arconia.openfeature.unleash.api-token=secret-token",
                "arconia.openfeature.unleash.project-name=default",
                "arconia.openfeature.unleash.name-prefix=book-",
                "arconia.openfeature.unleash.headers.X-Gateway-Key=gateway-secret",
                "arconia.openfeature.unleash.headers.Authorization=replaced-by-the-token").run(context -> {
                    UnleashStub.Request request = unleash.getRequests().getFirst();
                    assertThat(request.header("UNLEASH-APPNAME")).isEqualTo("library");
                    assertThat(request.header("UNLEASH-INSTANCEID")).isEqualTo("instance-7");
                    assertThat(request.header("Authorization")).isEqualTo("secret-token");
                    assertThat(request.query()).isEqualTo("project=default&namePrefix=book-");
                    assertThat(request.header("X-Gateway-Key")).isEqualTo("gateway-secret");
                });
    }

    @Test
    void whenMaxResponseSizeSetThenALargerResponseIsNotAccepted() {
        contextRunner.withPropertyValues("arconia.openfeature.unleash.max-response-size=100B")
                .run(context -> assertThat(context.getBean(Client.class).getProviderState()).isEqualTo(ProviderState.ERROR));
    }

    @Test
    void whenBackupFileSetThenTheFlagsAreKeptInIt(@TempDir Path directory) {
        Path backupFile = directory.resolve("flags.json");
        contextRunner.withPropertyValues("arconia.openfeature.unleash.backup-file=" + backupFile)
                .run(context -> assertThat(backupFile).hasContent(UnleashStub.FEATURES));
    }

    @Test
    void whenApplicationNameSetThenItIsTheNameShownInUnleash() {
        contextRunner.withPropertyValues("spring.application.name=bookshop")
                .run(context -> assertThat(unleash.getRequests().getFirst().header("UNLEASH-APPNAME")).isEqualTo("bookshop"));
    }

    @Test
    void whenConnectionDetailsDefinedThenTheyAreUsed() {
        UnleashConnectionDetails connectionDetails = new UnleashConnectionDetails() {
            @Override
            public URI getUrl() {
                return URI.create(unleash.getApiUrl());
            }

            @Override
            public String getApiToken() {
                return "token-from-details";
            }
        };
        contextRunner.withPropertyValues("arconia.openfeature.unleash.url=http://localhost:1/api", "arconia.openfeature.unleash.api-token=ignored")
                .withBean(UnleashConnectionDetails.class, () -> connectionDetails)
                .run(context -> {
                    assertThat(context.getBean(Client.class).getProviderState()).isEqualTo(ProviderState.READY);
                    assertThat(unleash.getRequests().getFirst().header("Authorization")).isEqualTo("token-from-details");
                });
    }

    @Test
    void whenUnleashUnreachableThenStartupContinuesWithDefaults() {
        contextRunner.withPropertyValues("arconia.openfeature.unleash.url=http://localhost:1/api").run(context -> {
            assertThat(context).hasNotFailed();
            Client client = context.getBean(Client.class);
            assertThat(client.getProviderState()).isEqualTo(ProviderState.ERROR);
            assertThat(client.getBooleanValue("book-management", false)).isFalse();
        });
    }

    @Test
    void whenUnleashUnreachableAndFailFastThenStartupFails() {
        contextRunner.withPropertyValues("arconia.openfeature.unleash.url=http://localhost:1/api", "arconia.openfeature.startup=fail-fast")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasStackTraceContaining("OpenFeature provider 'unleash' failed to initialize");
                });
    }

    @Test
    void whenFeatureGateUsedThenUnleashDecidesWithTheContributedContext() {
        String[] tenant = { "acme" };
        contextRunner.withBean(GatedService.class)
                .withBean(EvaluationContextContributor.class, () -> context -> context.add("tenantId", tenant[0]))
                .run(context -> {
                    GatedService service = context.getBean(GatedService.class);
                    assertThat(service.orders()).isEqualTo("orders");
                    tenant[0] = "other";
                    assertThatThrownBy(service::orders).isInstanceOf(FeatureNotAvailableException.class);
                    assertThatThrownBy(service::reports).isInstanceOf(FeatureNotAvailableException.class);
                    assertThat(context.getBean(Client.class)
                            .getBooleanValue("order-management", false, new ImmutableContext(Map.of("tenantId", new Value("acme"))))).isTrue();
                });
    }

    static class GatedService {

        @FeatureGate("order-management")
        String orders() {
            return "orders";
        }

        @FeatureGate("reporting")
        String reports() {
            return "reports";
        }

    }

}
