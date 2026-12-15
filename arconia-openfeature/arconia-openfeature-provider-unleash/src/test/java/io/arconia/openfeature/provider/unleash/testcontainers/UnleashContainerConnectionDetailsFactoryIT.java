package io.arconia.openfeature.provider.unleash.testcontainers;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.ImmutableContext;
import dev.openfeature.sdk.ProviderState;
import dev.openfeature.sdk.Value;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;

import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.provider.unleash.autoconfigure.UnleashConnectionDetails;
import io.arconia.openfeature.provider.unleash.autoconfigure.UnleashFeatureProviderAutoConfiguration;
import io.arconia.testcontainers.unleash.UnleashContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Integration tests for {@link UnleashContainerConnectionDetailsFactory}, and for the
 * provider against a real Unleash, including what Unleash records about the application.
 */
@SpringJUnitConfig
@TestPropertySource(properties = { "arconia.openfeature.unleash.app-name=unleash-it", "arconia.openfeature.unleash.instance-id=instance-it",
        "arconia.openfeature.unleash.metrics.interval=1s" })
@Testcontainers(disabledWithoutDocker = true)
class UnleashContainerConnectionDetailsFactoryIT {

    @Container
    @ServiceConnection
    static final UnleashContainer unleashContainer = new UnleashContainer("unleashorg/unleash-server:8.3.1")
            .withPostgresImage("postgres:19.0-alpine")
            .withImportFile(MountableFile.forClasspathResource("unleash-import.json"));

    @Autowired
    UnleashConnectionDetails connectionDetails;

    @Autowired
    Client client;

    @Test
    void whenContainerRunningThenConnectionDetailsPointToItsApi() {
        assertThat(connectionDetails.getUrl()).isEqualTo(URI.create(unleashContainer.getApiUrl()));
        assertThat(connectionDetails.getApiToken()).isNull();
    }

    @Test
    void whenFlagsImportedThenTheProviderEvaluatesThemAgainstTheRealUnleash() {
        assertThat(client.getProviderState()).isEqualTo(ProviderState.READY);
        assertThat(client.getBooleanValue("book-management", false)).isTrue();
        assertThat(client.getBooleanValue("reporting", true)).isFalse();
        assertThat(client.getBooleanValue("order-management", false, new ImmutableContext(Map.of("tenantId", new Value("acme"))))).isTrue();
        assertThat(client.getBooleanValue("order-management", true, new ImmutableContext(Map.of("tenantId", new Value("other"))))).isFalse();
        assertThat(client.getBooleanDetails("unknown", false).getErrorCode()).isNotNull();
    }

    @Test
    void whenFlagsEvaluatedThenTheRealUnleashRecordsTheApplicationAndTheUsage() {
        client.getBooleanValue("book-management", false);
        client.getBooleanValue("book-management", false);
        client.getBooleanValue("reporting", false);

        await().atMost(Duration.ofMinutes(2)).pollInterval(Duration.ofSeconds(2)).untilAsserted(() -> {
            String application = admin("/metrics/applications/unleash-it");
            assertThat(application).contains("\"instanceId\":\"instance-it\"").contains("arconia-openfeature-provider-unleash:");
        });
        await().atMost(Duration.ofMinutes(2)).pollInterval(Duration.ofSeconds(2)).untilAsserted(() -> {
            String usage = admin("/client-metrics/features/book-management");
            // The other tests evaluate the flag too, so only a count above zero is certain.
            assertThat(usage).containsPattern("\"yes\":[1-9]").contains("unleash-it");
        });
        await().atMost(Duration.ofMinutes(2)).pollInterval(Duration.ofSeconds(2))
                .untilAsserted(() -> assertThat(admin("/client-metrics/features/reporting")).containsPattern("\"no\":[1-9]"));
    }

    /**
     * Asks the admin API of Unleash, which needs no token since the container runs without authentication.
     */
    private static String admin(String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(unleashContainer.getApiUrl() + "/admin" + path)).GET().build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        return response.statusCode() + " " + response.body();
    }

    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({ UnleashFeatureProviderAutoConfiguration.class, OpenFeatureAutoConfiguration.class, RestClientAutoConfiguration.class })
    static class TestConfiguration {}

}
