package io.arconia.testcontainers.langfuse;

import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.github.dockerjava.api.model.Container;

import org.junit.jupiter.api.Test;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.ContainerLaunchException;
import org.testcontainers.containers.Network;
import org.testcontainers.junit.jupiter.EnabledIfDockerAvailable;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for {@link LangfuseContainer}.
 */
@EnabledIfDockerAvailable
class LangfuseContainerIT {

    private static final DockerImageName IMAGE = DockerImageName.parse("langfuse/langfuse:4.101");
    private static final String POSTGRES_IMAGE = "postgres:19.0-alpine";
    private static final String CLICKHOUSE_IMAGE = "clickhouse/clickhouse-server:26.11-distroless";
    private static final String REDIS_IMAGE = "redis:8.12-alpine";
    private static final String FLOCI_IMAGE = "floci/floci:2.7.0";

    private static final String TRACE_ID = "5b8efff798038103d269b633813fc60c";

    // Minimal OTLP/JSON payload with a single span.
    private static final String TRACES_PAYLOAD = """
            {
              "resourceSpans": [{
                "resource": { "attributes": [{ "key": "service.name", "value": { "stringValue": "langfuse-it" } }] },
                "scopeSpans": [{
                  "scope": { "name": "langfuse-it" },
                  "spans": [{
                    "traceId": "%s",
                    "spanId": "eee19b7ec3c1b174",
                    "name": "test-span",
                    "kind": 1,
                    "startTimeUnixNano": "%d",
                    "endTimeUnixNano": "%d"
                  }]
                }]
              }]
            }
            """;

    @Test
    void containerStartsAndIngestsOtlpTraces() throws Exception {
        try (var container = new LangfuseContainer(IMAGE)
                .withPostgresImage(POSTGRES_IMAGE)
                .withClickHouseImage(CLICKHOUSE_IMAGE)
                .withRedisImage(REDIS_IMAGE)
                .withFlociImage(FLOCI_IMAGE)
                .withEnv("LANGFUSE_INIT_USER_NAME", "Langfuse IT")) {
            container.start();
            // User-provided environment variables take precedence over the container defaults.
            assertThat(container.getEnvMap())
                    .containsEntry("TELEMETRY_ENABLED", "false")
                    .containsEntry("LANGFUSE_INIT_USER_NAME", "Langfuse IT");

            var httpClient = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
            long now = Instant.now().toEpochMilli() * 1_000_000;
            var exportRequest = HttpRequest.newBuilder(URI.create(container.getOtlpHttpUrl() + "/v1/traces"))
                    .header("Content-Type", "application/json")
                    .header("Authorization", container.getBasicAuthHeader())
                    .header(LangfuseContainer.OTLP_INGESTION_VERSION_HEADER, LangfuseContainer.OTLP_INGESTION_VERSION)
                    .POST(HttpRequest.BodyPublishers.ofString(TRACES_PAYLOAD.formatted(TRACE_ID, now, now + 1_000_000_000L)))
                    .build();
            var exportResponse = httpClient.send(exportRequest, HttpResponse.BodyHandlers.ofString());
            assertThat(exportResponse.statusCode()).as(exportResponse.body()).isBetween(200, 299);

            // The worker processes the ingested span asynchronously.
            var observationsRequest = HttpRequest.newBuilder(URI.create(container.getLangfuseUrl() + "/api/public/v2/observations?traceId=" + TRACE_ID))
                    .header("Authorization", container.getBasicAuthHeader())
                    .GET()
                    .build();
            HttpResponse<String> observationsResponse = null;
            Instant deadline = Instant.now().plus(Duration.ofMinutes(2));
            while (Instant.now().isBefore(deadline)) {
                observationsResponse = httpClient.send(observationsRequest, HttpResponse.BodyHandlers.ofString());
                if (observationsResponse.statusCode() == 200 && observationsResponse.body().contains("test-span")) {
                    break;
                }
                Thread.sleep(2000);
            }
            assertThat(observationsResponse).isNotNull();
            assertThat(observationsResponse.statusCode()).as(observationsResponse.body()).isEqualTo(200);
            assertThat(observationsResponse.body()).contains("test-span");

            // Media can be uploaded from the host, via the presigned URL returned by Langfuse.
            byte[] media = { 1, 2, 3, 4 };
            String mediaHash = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(media));
            var mediaRequest = HttpRequest.newBuilder(URI.create(container.getLangfuseUrl() + "/api/public/media"))
                    .header("Authorization", container.getBasicAuthHeader())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString("""
                            {"traceId":"%s","contentType":"image/png","contentLength":%d,"sha256Hash":"%s","field":"input"}"""
                            .formatted(TRACE_ID, media.length, mediaHash)))
                    .build();
            var mediaResponse = httpClient.send(mediaRequest, HttpResponse.BodyHandlers.ofString());
            Matcher uploadUrl = Pattern.compile("\"uploadUrl\"\\s*:\\s*\"([^\"]+)\"").matcher(mediaResponse.body());
            assertThat(uploadUrl.find()).as(mediaResponse.body()).isTrue();
            var uploadResponse = httpClient.send(HttpRequest.newBuilder(URI.create(uploadUrl.group(1)))
                    .header("Content-Type", "image/png")
                    .header("x-amz-checksum-sha256", mediaHash)
                    .PUT(HttpRequest.BodyPublishers.ofByteArray(media))
                    .build(), HttpResponse.BodyHandlers.ofString());
            assertThat(uploadResponse.statusCode()).as(uploadResponse.body()).isBetween(200, 299);

            // The initial user can sign in to the UI, also with a random port, since the sign-in page
            // doesn't follow the redirect to the NEXTAUTH_URL.
            var browser = HttpClient.newBuilder()
                    .version(HttpClient.Version.HTTP_1_1)
                    .cookieHandler(new CookieManager())
                    .build();
            var csrfResponse = browser.send(HttpRequest.newBuilder(URI.create(container.getLangfuseUrl() + "/api/auth/csrf")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            Matcher csrfToken = Pattern.compile("\"csrfToken\"\\s*:\\s*\"([^\"]+)\"").matcher(csrfResponse.body());
            assertThat(csrfToken.find()).as(csrfResponse.body()).isTrue();
            String form = "csrfToken=%s&email=%s&password=%s&json=true".formatted(csrfToken.group(1),
                    URLEncoder.encode(LangfuseContainer.DEFAULT_USER_EMAIL, StandardCharsets.UTF_8),
                    URLEncoder.encode(LangfuseContainer.DEFAULT_USER_PASSWORD, StandardCharsets.UTF_8));
            var signInResponse = browser.send(HttpRequest.newBuilder(URI.create(container.getLangfuseUrl() + "/api/auth/callback/credentials"))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(form))
                    .build(), HttpResponse.BodyHandlers.ofString());
            assertThat(signInResponse.statusCode()).as(signInResponse.body()).isEqualTo(200);
            var sessionResponse = browser.send(HttpRequest.newBuilder(URI.create(container.getLangfuseUrl() + "/api/auth/session")).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(sessionResponse.body()).contains(LangfuseContainer.DEFAULT_USER_EMAIL);

            // The containers Langfuse needs are removed together with it, and so is the network created for them.
            String networkId = container.getNetwork().getId();
            List<String> containerIds = containersOnNetwork(networkId);
            assertThat(containerIds).hasSize(6);
            // The worker runs the same version as Langfuse, unless its image is set explicitly.
            // Podman reports the fully qualified name, such as docker.io/langfuse/langfuse-worker:4.101.
            assertThat(existingContainers(containerIds)).extracting(Container::getImage)
                    .anySatisfy(image -> assertThat(image).endsWith("langfuse/langfuse-worker:4.101"));

            container.stop();
            assertThat(existingContainers(containerIds)).isEmpty();
            assertThat(networkExists(networkId)).isFalse();

            // The defaults are computed again on the next start, since some depend on the containers Langfuse needs.
            assertThat(container.getEnvMap()).containsOnlyKeys("LANGFUSE_INIT_USER_NAME");
        }
    }

    @Test
    void containerStopsDependenciesAndKeepsProvidedNetworkWhenStartFails() {
        try (var network = Network.newNetwork();
                var container = new LangfuseContainer(IMAGE)
                        .withPostgresImage(POSTGRES_IMAGE)
                        .withClickHouseImage(CLICKHOUSE_IMAGE)
                        .withRedisImage(REDIS_IMAGE)
                        .withFlociImage(FLOCI_IMAGE)
                        .withNetwork(network)
                        // Fails once the containers Langfuse needs are running, before the Langfuse container is created.
                        .withCreateContainerCmdModifier(cmd -> {
                            throw new IllegalStateException("Simulated failure");
                        })) {
            assertThatThrownBy(container::start).isInstanceOf(ContainerLaunchException.class);
            assertThat(containersOnNetwork(network.getId())).isEmpty();
            // The network is provided by the caller, which may attach other containers to it.
            assertThat(networkExists(network.getId())).isTrue();
        }
    }

    @Test
    void containerAcceptsTheImageFromTheLangfuseRegistry() {
        try (var container = new LangfuseContainer("docker.langfuse.com/langfuse/langfuse:4.101")) {
            assertThat(container.getDockerImageName()).isEqualTo("docker.langfuse.com/langfuse/langfuse:4.101");
        }
    }

    @Test
    void containerRequiresWorkerImageWhenImageIsPinnedByDigest() {
        try (var container = new LangfuseContainer("langfuse/langfuse@sha256:" + "a".repeat(64))) {
            assertThatThrownBy(container::start)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("withWorkerImage()");
            assertThat(container.getNetwork()).isNull();
        }
    }

    private static List<String> containersOnNetwork(String networkId) {
        return DockerClientFactory.instance().client().listContainersCmd()
                .withShowAll(true)
                .withNetworkFilter(List.of(networkId))
                .exec()
                .stream()
                .map(Container::getId)
                .toList();
    }

    private static List<Container> existingContainers(List<String> containerIds) {
        return DockerClientFactory.instance().client().listContainersCmd()
                .withShowAll(true)
                .withIdFilter(containerIds)
                .exec();
    }

    private static boolean networkExists(String networkId) {
        return !DockerClientFactory.instance().client().listNetworksCmd()
                .withIdFilter(networkId)
                .exec()
                .isEmpty();
    }

}
