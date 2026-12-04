package io.arconia.dev.services.pulsar;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.pulsar.autoconfigure.PulsarConnectionDetails;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.pulsar.PulsarContainer;

import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;
import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link PulsarDevServicesAutoConfiguration}.
 */
class PulsarDevServicesAutoConfigurationTests extends BaseDevServicesAutoConfigurationTests {

    PulsarDevServicesAutoConfigurationTests() {
        super(PulsarDevServicesAutoConfiguration.class, "pulsar", PulsarContainer.class, PulsarConnectionDetails.class);
    }

    @Override
    protected GenericContainer<?> createDiscoverableContainer(String ownerId) {
        var properties = new PulsarDevServicesProperties();
        return asDiscoverableContainer(PulsarDevServicesAutoConfiguration.createContainer(properties), properties, ownerId);
    }

    @Override
    protected Map<String, Integer> additionalFixedPortProperties() {
        return Map.of("admin-port", PulsarContainer.BROKER_HTTP_PORT);
    }

    @Override
    protected void assertDiscoveredConnectionDetails(AssertableApplicationContext context, GenericContainer<?> discoveredContainer) {
        PulsarContainer container = (PulsarContainer) discoveredContainer;
        PulsarConnectionDetails connectionDetails = context.getBean(PulsarConnectionDetails.class);
        assertThat(connectionDetails.getBrokerUrl()).isEqualTo(container.getPulsarBrokerUrl());
        assertThat(connectionDetails.getAdminUrl()).isEqualTo(container.getHttpServiceUrl());
    }

    @Test
    @DisabledIfDockerUnavailable
    void devServiceLinksExposeTheAdminApi() {
        contextRunnerWithContainerLifecycle().run(context -> {
            var container = context.getBean(getContainerClass());
            List<DevServiceLink> links = context.getBean(DevServiceRegistration.class).getLinks();
            assertThat(links).extracting(DevServiceLink::label).containsExactly("Pulsar Admin API");
            assertThat(links).extracting(DevServiceLink::url).containsExactly(
                    "http://" + container.getHost() + ":" + container.getMappedPort(PulsarContainer.BROKER_HTTP_PORT));
        });
    }

}
