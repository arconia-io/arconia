package io.arconia.dev.services.elasticsearch;

import java.time.Duration;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.elasticsearch.autoconfigure.ElasticsearchClientAutoConfiguration;
import org.springframework.boot.elasticsearch.autoconfigure.ElasticsearchConnectionDetails;
import org.springframework.boot.elasticsearch.autoconfigure.ElasticsearchConnectionDetails.Node.Protocol;
import org.springframework.boot.elasticsearch.autoconfigure.ElasticsearchRestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.testcontainers.lifecycle.TestcontainersLifecycleApplicationContextInitializer;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.nodes.stats.NodeStatsMetric;

import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for the Elasticsearch Dev Service: the application connects to it through
 * Spring Boot's service connection, over plain HTTP.
 */
@DisabledIfDockerUnavailable
class ElasticsearchDevServicesIT {

    private static final String STARTUP_TIMEOUT = "arconia.dev.services.elasticsearch.startup-timeout=180s";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ElasticsearchDevServicesAutoConfiguration.class,
                    ServiceConnectionAutoConfiguration.class, ElasticsearchRestClientAutoConfiguration.class,
                    ElasticsearchClientAutoConfiguration.class))
            .withInitializer(new TestcontainersLifecycleApplicationContextInitializer())
            .withPropertyValues(STARTUP_TIMEOUT);

    @Test
    void applicationConnectsOverHttpByDefault() {
        contextRunner.run(context -> {
            ElasticsearchConnectionDetails connectionDetails = context.getBean(ElasticsearchConnectionDetails.class);
            assertThat(connectionDetails.getSslBundle()).isNull();
            assertThat(connectionDetails.getNodes()).singleElement().satisfies(node -> assertThat(node.protocol()).isEqualTo(Protocol.HTTP));
            ElasticsearchClient client = context.getBean(ElasticsearchClient.class);
            assertClusterIsReachable(client);
            // The heap the dev service configures wins over the 2 GB Testcontainers sets.
            assertThat(client.nodes().stats(stats -> stats.metric(NodeStatsMetric.Jvm)).nodes().values())
                    .singleElement()
                    .satisfies(node -> assertThat(node.jvm().mem().heapMaxInBytes()).isLessThanOrEqualTo(1024L * 1024 * 1024));
        });
    }

    /**
     * Elasticsearch reports itself started before its security index is ready, which the
     * first authenticated requests answer with a 503, so the check is retried for a while.
     */
    private static void assertClusterIsReachable(ElasticsearchClient client) {
        Awaitility.await()
                .atMost(Duration.ofSeconds(60))
                .pollInterval(Duration.ofSeconds(1))
                .ignoreExceptions()
                .untilAsserted(() -> assertThat(client.cluster().health().numberOfNodes())
                        .isEqualTo(1));
    }

}
