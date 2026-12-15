package io.arconia.dev.services.unleash;

import java.util.List;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.ProviderState;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.testcontainers.containers.GenericContainer;

import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;
import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;
import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.provider.unleash.autoconfigure.UnleashConnectionDetails;
import io.arconia.openfeature.provider.unleash.autoconfigure.UnleashFeatureProviderAutoConfiguration;
import io.arconia.testcontainers.unleash.UnleashContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link UnleashDevServicesAutoConfiguration}.
 */
class UnleashDevServicesAutoConfigurationTests extends BaseDevServicesAutoConfigurationTests {

    UnleashDevServicesAutoConfigurationTests() {
        super(UnleashDevServicesAutoConfiguration.class, "unleash", UnleashContainer.class, UnleashConnectionDetails.class);
    }

    @Override
    protected GenericContainer<?> createDiscoverableContainer(String ownerId) {
        var properties = new UnleashDevServicesProperties();
        return asDiscoverableContainer(UnleashDevServicesAutoConfiguration.createContainer(properties), properties, ownerId);
    }

    @Override
    protected void assertDiscoveredConnectionDetails(AssertableApplicationContext context, GenericContainer<?> discoveredContainer) {
        UnleashContainer container = (UnleashContainer) discoveredContainer;
        UnleashConnectionDetails connectionDetails = context.getBean(UnleashConnectionDetails.class);
        assertThat(connectionDetails.getUrl()).hasToString(container.getApiUrl());
        assertThat(connectionDetails.getApiToken()).isNull();
    }

    @Test
    void whenImportPathSetThenUnleashImportsTheFile() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.unleash.import-path=classpath:unleash-import.json")
                .run(context -> {
                    var container = context.getBean(UnleashContainer.class);
                    assertThat(container.getEnvMap()).containsKey("IMPORT_FILE");
                });
    }

    @Test
    void whenNoImportPathThenNothingIsImported() {
        getContextRunner().run(context -> {
            var container = context.getBean(UnleashContainer.class);
            assertThat(container.getEnvMap()).doesNotContainKey("IMPORT_FILE");
        });
    }

    @Test
    void whenImportPathDoesNotExistThenStartupFails() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.unleash.import-path=classpath:missing.json")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    @DisabledIfDockerUnavailable
    void whenDevServiceRunningThenTheProviderServesTheImportedFlagsAndTheUiIsLinked() {
        contextRunnerWithContainerLifecycle()
                .withConfiguration(AutoConfigurations.of(ServiceConnectionAutoConfiguration.class, UnleashFeatureProviderAutoConfiguration.class,
                        OpenFeatureAutoConfiguration.class, RestClientAutoConfiguration.class))
                .withPropertyValues("arconia.dev.services.unleash.import-path=unleash-import.json")
                .run(context -> {
                    var container = context.getBean(UnleashContainer.class);
                    Client client = context.getBean(Client.class);
                    assertThat(context.getBean(UnleashConnectionDetails.class).getUrl()).hasToString(container.getApiUrl());
                    assertThat(client.getProviderState()).isEqualTo(ProviderState.READY);
                    assertThat(client.getBooleanValue("book-management", false)).isTrue();
                    assertThat(client.getBooleanValue("reporting", true)).isFalse();

                    List<DevServiceLink> links = context.getBean(DevServiceRegistration.class).getLinks();
                    assertThat(links).extracting(DevServiceLink::label).containsExactly("Unleash UI");
                    assertThat(links.getFirst().url()).isEqualTo(container.getUnleashUrl());
                });
    }

}
