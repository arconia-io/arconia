package io.arconia.openfeature.provider.unleash.autoconfigure;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.ProviderState;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;

import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.testcontainers.unleash.UnleashContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for {@link UnleashFeatureProviderAutoConfiguration} against a real
 * Unleash that asks for an API token, as an Unleash in production does.
 */
@Testcontainers(disabledWithoutDocker = true)
class UnleashFeatureProviderAutoConfigurationIT {

    private static final String API_TOKEN = "default:development.unleash-insecure-api-token";

    @Container
    static final UnleashContainer unleashContainer = new UnleashContainer("unleashorg/unleash-server:8.4.0")
            .withPostgresImage("postgres:19.0-alpine")
            .withEnv("AUTH_TYPE", "open-source")
            .withEnv("INIT_CLIENT_API_TOKENS", API_TOKEN)
            .withImportFile(MountableFile.forClasspathResource("unleash-import.json"));

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(UnleashFeatureProviderAutoConfiguration.class, OpenFeatureAutoConfiguration.class,
                    RestClientAutoConfiguration.class))
            .withPropertyValues("arconia.openfeature.unleash.metrics.enabled=false");

    @Test
    void whenApiTokenValidThenTheFlagsAreFetched() {
        contextRunner.withPropertyValues("arconia.openfeature.unleash.url=" + unleashContainer.getApiUrl(),
                "arconia.openfeature.unleash.api-token=" + API_TOKEN).run(context -> {
                    Client client = context.getBean(Client.class);
                    assertThat(client.getProviderState()).isEqualTo(ProviderState.READY);
                    assertThat(client.getBooleanValue("book-management", false)).isTrue();
                    assertThat(client.getBooleanValue("reporting", true)).isFalse();
                });
    }

    @Test
    void whenApiTokenWrongThenFatal() {
        contextRunner.withPropertyValues("arconia.openfeature.unleash.url=" + unleashContainer.getApiUrl(),
                "arconia.openfeature.unleash.api-token=default:development.wrong").run(context -> {
                    Client client = context.getBean(Client.class);
                    assertThat(client.getProviderState()).isEqualTo(ProviderState.FATAL);
                    assertThat(client.getBooleanValue("book-management", false)).isFalse();
                });
    }

    @Test
    void whenApiTokenMissingThenFatal() {
        contextRunner.withPropertyValues("arconia.openfeature.unleash.url=" + unleashContainer.getApiUrl())
                .run(context -> assertThat(context.getBean(Client.class).getProviderState()).isEqualTo(ProviderState.FATAL));
    }

}
