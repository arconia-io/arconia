package io.arconia.dev.services.neo4j;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.neo4j.driver.AuthTokens;
import org.springframework.boot.neo4j.autoconfigure.Neo4jConnectionDetails;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.WaitAllStrategy;
import org.testcontainers.containers.wait.strategy.WaitStrategy;
import org.testcontainers.neo4j.Neo4jContainer;

import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;
import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link Neo4jDevServicesAutoConfiguration}.
 */
class Neo4jDevServicesAutoConfigurationTests extends BaseDevServicesAutoConfigurationTests {

    Neo4jDevServicesAutoConfigurationTests() {
        super(Neo4jDevServicesAutoConfiguration.class, "neo4j", Neo4jContainer.class, Neo4jConnectionDetails.class);
    }

    @Override
    protected GenericContainer<?> createDiscoverableContainer(String ownerId) {
        var properties = new Neo4jDevServicesProperties();
        return asDiscoverableContainer(Neo4jDevServicesAutoConfiguration.createContainer(properties), properties, ownerId);
    }

    @Override
    protected Map<String, Integer> additionalFixedPortProperties() {
        return Map.of("browser-port", ArconiaNeo4jContainer.HTTP_PORT);
    }

    @Override
    protected void assertDiscoveredConnectionDetails(AssertableApplicationContext context, GenericContainer<?> discoveredContainer) {
        Neo4jContainer container = (Neo4jContainer) discoveredContainer;
        Neo4jConnectionDetails connectionDetails = context.getBean(Neo4jConnectionDetails.class);
        assertThat(connectionDetails.getUri()).isEqualTo(URI.create(container.getBoltUrl()));
        assertThat(connectionDetails.getAuthToken()).isEqualTo(AuthTokens.basic("neo4j", container.getAdminPassword()));
    }

    @Test
    void passwordApplied() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.neo4j.password=secret-password")
                .run(context -> assertThat(context.getBean(Neo4jContainer.class).getAdminPassword()).isEqualTo("secret-password"));
    }

    @Test
    void passwordTooShortFails() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.neo4j.password=secret")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context).getFailure().hasMessageContaining("must be at least 8 characters long");
                });
    }

    @Test
    void passwordTooShortAppliedWhenMinimumLengthLowered() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.neo4j.password=secret",
                        "arconia.dev.services.neo4j.environment.NEO4J_dbms_security_auth__minimum__password__length=4")
                .run(context -> assertThat(context.getBean(Neo4jContainer.class).getAdminPassword()).isEqualTo("secret"));
    }

    @Test
    void waitStrategyIsOwnedByTheContainerAndFollowsTheStartupTimeout() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.neo4j.startup-timeout=45s")
                .run(context -> {
                    var container = context.getBean(Neo4jContainer.class);
                    // The container declares wait strategies of its own, so the startup timeout
                    // applies to them alone rather than to the ones Testcontainers shares by default.
                    var waitStrategy = (WaitAllStrategy) ReflectionTestUtils.getField(container, "waitStrategy");
                    assertThat(waitStrategy).isNotNull();
                    assertThat(ReflectionTestUtils.getField(waitStrategy, "timeout")).isEqualTo(Duration.ofSeconds(45));
                    @SuppressWarnings("unchecked")
                    var strategies = (List<WaitStrategy>) ReflectionTestUtils.getField(waitStrategy, "strategies");
                    assertThat(strategies).hasSize(2).doesNotContain(Neo4jContainer.WAIT_FOR_BOLT);
                    assertThat(ReflectionTestUtils.getField(strategies.getFirst(), "regEx")).isEqualTo(ArconiaNeo4jContainer.BOLT_READY_REGEX);
                    assertThat(ReflectionTestUtils.getField(Neo4jContainer.WAIT_FOR_BOLT, "startupTimeout")).isNotEqualTo(Duration.ofSeconds(45));
                });
    }

    @Test
    void emptyPasswordTurnsOffAuthentication() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.neo4j.password=")
                .run(context -> assertThat(context.getBean(Neo4jContainer.class).getAdminPassword()).isNull());
    }

    @Test
    @DisabledIfDockerUnavailable
    void neo4jBrowserLinkedAndBoltAdvertisedAtMappedPort() {
        contextRunnerWithContainerLifecycle().run(context -> {
            var container = context.getBean(Neo4jContainer.class);
            String browserBaseUrl = "http://" + container.getHost() + ":" + container.getMappedPort(ArconiaNeo4jContainer.HTTP_PORT);

            List<DevServiceLink> links = context.getBean(DevServiceRegistration.class).getLinks();
            assertThat(links).extracting(DevServiceLink::label).containsExactly("Neo4j Browser");
            assertThat(links).extracting(DevServiceLink::url).containsExactly(browserBaseUrl + "/browser/");

            // Neo4j Browser connects to the Bolt address Neo4j reports here, which has to be the mapped port.
            try (HttpClient httpClient = HttpClient.newHttpClient()) {
                HttpResponse<String> response = httpClient.send(HttpRequest.newBuilder(URI.create(browserBaseUrl + "/")).build(),
                        HttpResponse.BodyHandlers.ofString());
                assertThat(response.body()).contains("\"bolt_direct\":\"" + container.getBoltUrl() + "\"");
            }
        });
    }

}
