package io.arconia.dev.services.elasticsearch;

import org.junit.jupiter.api.Test;
import org.springframework.boot.elasticsearch.autoconfigure.ElasticsearchConnectionDetails;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.elasticsearch.ElasticsearchContainer;

import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link ElasticsearchDevServicesAutoConfiguration}.
 */
class ElasticsearchDevServicesAutoConfigurationTests extends BaseDevServicesAutoConfigurationTests {

    ElasticsearchDevServicesAutoConfigurationTests() {
        super(ElasticsearchDevServicesAutoConfiguration.class, "elasticsearch", ElasticsearchContainer.class, ElasticsearchConnectionDetails.class);
    }

    @Override
    protected GenericContainer<?> createDiscoverableContainer(String ownerId) {
        var properties = new ElasticsearchDevServicesProperties();
        return asDiscoverableContainer(ElasticsearchDevServicesAutoConfiguration.createContainer(properties), properties, ownerId);
    }

    @Override
    protected void assertDiscoveredConnectionDetails(AssertableApplicationContext context, GenericContainer<?> discoveredContainer) {
        ElasticsearchConnectionDetails connectionDetails = context.getBean(ElasticsearchConnectionDetails.class);
        assertThat(connectionDetails.getNodes()).singleElement().satisfies(node -> {
            assertThat(node.hostname()).isEqualTo(discoveredContainer.getHost());
            assertThat(node.port()).isEqualTo(discoveredContainer.getMappedPort(ElasticsearchDevServicesAutoConfiguration.ELASTICSEARCH_DEFAULT_PORT));
        });
        assertThat(connectionDetails.getUsername()).isEqualTo("elastic");
        assertThat(connectionDetails.getPassword())
                .isEqualTo(discoveredContainer.getEnvMap().get("ELASTIC_PASSWORD"));
    }

    @Test
    void heapSizedForDevelopmentByDefault() {
        getContextRunner().run(context -> assertThat(context.getBean(getContainerClass()).getEnvMap())
                .containsEntry(ElasticsearchDevServicesAutoConfiguration.JAVA_OPTS, ElasticsearchDevServicesAutoConfiguration.DEFAULT_JAVA_OPTS));
    }

    @Test
    void heapConfigurableThroughTheEnvironment() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.%s.environment.ES_JAVA_OPTS=-Xms1g -Xmx2g".formatted(getServiceName()))
                .run(context -> assertThat(context.getBean(getContainerClass()).getEnvMap())
                        .containsEntry(ElasticsearchDevServicesAutoConfiguration.JAVA_OPTS, "-Xms1g -Xmx2g"));
    }

    @Test
    void httpSslDisabledByDefault() {
        getContextRunner().run(context -> assertThat(context.getBean(getContainerClass()).getEnvMap())
                .containsEntry(ElasticsearchDevServicesAutoConfiguration.HTTP_SSL_ENABLED, "false"));
    }

}
