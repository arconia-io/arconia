package io.arconia.testcontainers.langfuse;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.stream.Stream;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.exception.ConflictException;

import io.floci.testcontainers.FlociContainer;

import org.jspecify.annotations.Nullable;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.clickhouse.ClickHouseContainer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.Base58;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.TestcontainersConfiguration;

import io.arconia.testcontainers.redis.RedisContainer;

/**
 * A {@link GenericContainer} for Langfuse.
 * <p>
 * It runs the Langfuse web application and manages the containers it needs: the Langfuse
 * worker, PostgreSQL, ClickHouse, Redis, and Floci as S3-compatible blob storage. They are
 * started before Langfuse, except for the worker, which starts once Langfuse has run its database
 * migrations, and they're stopped together with it.
 * <p>
 * Langfuse is initialized with an organization, a project with API keys, and a user, so that
 * telemetry data can be sent and explored right away.
 * <p>
 * The Langfuse server closes plaintext HTTP connections that request an upgrade to HTTP/2 (h2c), as the
 * JDK HTTP client does by default, so the OTLP endpoint (see {@link #getOtlpHttpUrl()}) needs a client
 * using HTTP/1.1 (see <a href="https://github.com/open-telemetry/opentelemetry-java/issues/8982">opentelemetry-java#8982</a>).
 * <p>
 * If a network is set on this container via {@link #withNetwork(Network)} before starting,
 * Langfuse and the containers it needs join that network. Otherwise, a private network is
 * created automatically, and it's removed when the container is stopped.
 * When no network is set and they're reused via {@link #withReuse(boolean)}, which also needs reuse
 * enabled in the Testcontainers configuration, they join the {@code arconia-langfuse} network instead, which
 * stays after the containers stop so that they find it again on the next run.
 */
public class LangfuseContainer extends GenericContainer<LangfuseContainer> {

    private static final DockerImageName DEFAULT_IMAGE_NAME = DockerImageName.parse("langfuse/langfuse");

    private static final DockerImageName LANGFUSE_REGISTRY_IMAGE_NAME = DockerImageName.parse("docker.langfuse.com/langfuse/langfuse");

    private static final DockerImageName DEFAULT_WORKER_IMAGE_NAME = DockerImageName.parse("langfuse/langfuse-worker");

    private static final DockerImageName DEFAULT_POSTGRES_IMAGE_NAME = DockerImageName.parse("postgres");

    private static final DockerImageName DEFAULT_CLICKHOUSE_IMAGE_NAME = DockerImageName.parse("clickhouse/clickhouse-server");

    private static final DockerImageName DEFAULT_REDIS_IMAGE_NAME = DockerImageName.parse("redis");

    private static final DockerImageName DEFAULT_FLOCI_IMAGE_NAME = DockerImageName.parse("floci/floci");

    private static final String LANGFUSE_NETWORK_ALIAS = "langfuse";
    private static final String POSTGRES_NETWORK_ALIAS = "langfuse-postgres";
    private static final String CLICKHOUSE_NETWORK_ALIAS = "langfuse-clickhouse";
    private static final String REDIS_NETWORK_ALIAS = "langfuse-redis";
    private static final String FLOCI_NETWORK_ALIAS = "langfuse-floci";

    private static final String BUCKET_NAME = "langfuse";

    private static final int WORKER_HTTP_PORT = 3030;

    private static final Duration DEFAULT_STARTUP_TIMEOUT = Duration.ofMinutes(2);

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);

    private static final Duration BUCKET_CREATION_TIMEOUT = Duration.ofSeconds(30);

    // Named network used in reuse mode so the Docker network UUID is stable across JVM restarts,
    // keeping the container hash deterministic and allowing Testcontainers to find the existing container.
    private static final String REUSE_NETWORK_NAME = "arconia-langfuse";

    /**
     * Port of the Langfuse web application, which serves the UI and the APIs, including OTLP.
     */
    public static final int HTTP_PORT = 3000;

    /**
     * Path of the OTLP/HTTP endpoint, to which the path {@code /v1/traces} is appended.
     */
    public static final String OTLP_PATH = "/api/public/otel";

    /**
     * Name of the header that selects the current ingestion of OpenTelemetry data in Langfuse, with
     * the value {@link #OTLP_INGESTION_VERSION}.
     */
    public static final String OTLP_INGESTION_VERSION_HEADER = "x-langfuse-ingestion-version";

    /**
     * Value of the {@link #OTLP_INGESTION_VERSION_HEADER} header.
     */
    public static final String OTLP_INGESTION_VERSION = "4";

    /**
     * Public API key of the Langfuse project, unless set via the {@code LANGFUSE_INIT_PROJECT_PUBLIC_KEY} environment variable.
     */
    static final String DEFAULT_PUBLIC_KEY = "pk-lf-arconia";

    /**
     * Secret API key of the Langfuse project, unless set via the {@code LANGFUSE_INIT_PROJECT_SECRET_KEY} environment variable.
     */
    static final String DEFAULT_SECRET_KEY = "sk-lf-arconia";

    /**
     * Email of the Langfuse user, unless set via the {@code LANGFUSE_INIT_USER_EMAIL} environment variable.
     */
    static final String DEFAULT_USER_EMAIL = "arconia@example.com";

    /**
     * Password of the Langfuse user, unless set via the {@code LANGFUSE_INIT_USER_PASSWORD} environment variable.
     */
    static final String DEFAULT_USER_PASSWORD = "password";

    private final DockerImageName langfuseImageName;

    private @Nullable DockerImageName workerImageName;

    private DockerImageName postgresImageName = DEFAULT_POSTGRES_IMAGE_NAME;

    private DockerImageName clickHouseImageName = DEFAULT_CLICKHOUSE_IMAGE_NAME;

    private DockerImageName redisImageName = DEFAULT_REDIS_IMAGE_NAME;

    private DockerImageName flociImageName = DEFAULT_FLOCI_IMAGE_NAME;

    // The containers Langfuse needs, created when it starts and stopped together with it.
    private List<GenericContainer<?>> dependencies = List.of();

    // The environment variables set by default when Langfuse starts. Some depend on the containers it needs,
    // such as the mapped port of Floci, so they're removed when it stops and computed again on the next start.
    private final Set<String> defaultEnvNames = new HashSet<>();

    private @Nullable Network privateNetwork;

    // Applied to the worker too, which starts after Langfuse and has its own wait strategy.
    private Duration startupTimeout = DEFAULT_STARTUP_TIMEOUT;

    // Outside reuse, the supporting containers get aliases of their own, so that several instances can share
    // a network. It's drawn once, so that the defaults set from it stay valid when the same instance restarts.
    private final String instanceAliasSuffix = "-" + Base58.randomString(6).toLowerCase(Locale.ROOT);

    /**
     * Creates a container for the given Langfuse image, compatible with {@code langfuse/langfuse}
     * or {@code docker.langfuse.com/langfuse/langfuse}.
     */
    public LangfuseContainer(DockerImageName imageName) {
        super(imageName);
        imageName.assertCompatibleWith(DEFAULT_IMAGE_NAME, LANGFUSE_REGISTRY_IMAGE_NAME);
        this.langfuseImageName = imageName;
        addExposedPorts(HTTP_PORT);
        // Langfuse runs its database migrations at startup, which makes it slow to come up.
        this.waitingFor(Wait.forHttp("/api/public/health").forPort(HTTP_PORT).forStatusCode(200)
                .withStartupTimeout(DEFAULT_STARTUP_TIMEOUT));
    }

    /**
     * Creates a container for the given Langfuse image, compatible with {@code langfuse/langfuse}
     * or {@code docker.langfuse.com/langfuse/langfuse}.
     */
    public LangfuseContainer(String imageName) {
        this(DockerImageName.parse(imageName));
    }

    /**
     * Sets how long to wait for each part of the service to start: the containers Langfuse needs,
     * then Langfuse, and then its worker.
     */
    @Override
    public LangfuseContainer withStartupTimeout(Duration startupTimeout) {
        this.startupTimeout = startupTimeout;
        return super.withStartupTimeout(startupTimeout);
    }

    /**
     * Sets the image of the Langfuse worker, compatible with {@code langfuse/langfuse-worker}.
     * <p>
     * By default, the worker uses the image of Langfuse with {@code -worker} appended to its name and the same version,
     * such as {@code langfuse/langfuse-worker:4.92} for {@code langfuse/langfuse:4.92}, since Langfuse and its worker
     * must run the same version. Set it explicitly when that name doesn't exist, such as in a registry mirror with
     * other names, or when the image of Langfuse is pinned by digest.
     */
    public LangfuseContainer withWorkerImage(DockerImageName imageName) {
        this.workerImageName = imageName.asCompatibleSubstituteFor(DEFAULT_WORKER_IMAGE_NAME);
        return self();
    }

    /**
     * Sets the image of the Langfuse worker, compatible with {@code langfuse/langfuse-worker}.
     * See {@link #withWorkerImage(DockerImageName)} for the default.
     */
    public LangfuseContainer withWorkerImage(String imageName) {
        return withWorkerImage(DockerImageName.parse(imageName));
    }

    /**
     * Sets the image of PostgreSQL, compatible with {@code postgres}.
     */
    public LangfuseContainer withPostgresImage(DockerImageName imageName) {
        this.postgresImageName = imageName.asCompatibleSubstituteFor(DEFAULT_POSTGRES_IMAGE_NAME);
        return self();
    }

    /**
     * Sets the image of PostgreSQL, compatible with {@code postgres}.
     */
    public LangfuseContainer withPostgresImage(String imageName) {
        return withPostgresImage(DockerImageName.parse(imageName));
    }

    /**
     * Sets the image of ClickHouse, compatible with {@code clickhouse/clickhouse-server}.
     */
    public LangfuseContainer withClickHouseImage(DockerImageName imageName) {
        this.clickHouseImageName = imageName.asCompatibleSubstituteFor(DEFAULT_CLICKHOUSE_IMAGE_NAME);
        return self();
    }

    /**
     * Sets the image of ClickHouse, compatible with {@code clickhouse/clickhouse-server}.
     */
    public LangfuseContainer withClickHouseImage(String imageName) {
        return withClickHouseImage(DockerImageName.parse(imageName));
    }

    /**
     * Sets the image of Redis, compatible with {@code redis}.
     */
    public LangfuseContainer withRedisImage(DockerImageName imageName) {
        this.redisImageName = imageName.asCompatibleSubstituteFor(DEFAULT_REDIS_IMAGE_NAME);
        return self();
    }

    /**
     * Sets the image of Redis, compatible with {@code redis}.
     */
    public LangfuseContainer withRedisImage(String imageName) {
        return withRedisImage(DockerImageName.parse(imageName));
    }

    /**
     * Sets the image of Floci, compatible with {@code floci/floci}.
     */
    public LangfuseContainer withFlociImage(DockerImageName imageName) {
        this.flociImageName = imageName.asCompatibleSubstituteFor(DEFAULT_FLOCI_IMAGE_NAME);
        return self();
    }

    /**
     * Sets the image of Floci, compatible with {@code floci/floci}.
     */
    public LangfuseContainer withFlociImage(String imageName) {
        return withFlociImage(DockerImageName.parse(imageName));
    }

    /**
     * Starts the containers Langfuse needs, then Langfuse and its worker. If any of them fails to start,
     * all of them are stopped.
     */
    @Override
    public void start() {
        if (getContainerId() != null) {
            return;
        }

        DockerImageName workerImage = resolveWorkerImageName();

        // Testcontainers reuses the containers only when reuse is also enabled in its configuration.
        // Otherwise, they're removed as usual, and so must be the network.
        boolean reuse = isShouldBeReused() && TestcontainersConfiguration.getInstance().environmentSupportsReuse();
        // Reused containers keep fixed aliases, since they're part of the configuration Testcontainers finds them by.
        String aliasSuffix = reuse ? "" : instanceAliasSuffix;

        // A network set before starting, such as the one shared by the Arconia Dev Services,
        // is used as it is and never closed here, since other containers may be attached to it.
        Network network = getNetwork();
        if (network == null) {
            if (reuse) {
                network = resolveNamedNetwork();
            } else {
                network = Network.newNetwork();
                privateNetwork = network;
            }
            withNetwork(network);
        }
        withNetworkAliases(LANGFUSE_NETWORK_ALIAS);

        PostgreSQLContainer postgres = new PostgreSQLContainer(postgresImageName)
                .withNetwork(network)
                .withNetworkAliases(POSTGRES_NETWORK_ALIAS + aliasSuffix)
                .withStartupTimeout(startupTimeout)
                .withReuse(reuse);
        ClickHouseContainer clickHouse = new ClickHouseContainer(clickHouseImageName)
                .withNetwork(network)
                .withNetworkAliases(CLICKHOUSE_NETWORK_ALIAS + aliasSuffix)
                .withStartupTimeout(startupTimeout)
                .withReuse(reuse);
        RedisContainer redis = new RedisContainer(redisImageName)
                .withNetwork(network)
                .withNetworkAliases(REDIS_NETWORK_ALIAS + aliasSuffix)
                .withStartupTimeout(startupTimeout)
                .withReuse(reuse);
        // Only S3 is needed, as blob storage for the ingested events and media.
        FlociContainer floci = new FlociContainer(flociImageName)
                .disableAllServices()
                .withS3Config(s3 -> s3.enabled(true))
                .withNetwork(network)
                .withNetworkAliases(FLOCI_NETWORK_ALIAS + aliasSuffix)
                .withStartupTimeout(startupTimeout)
                .withReuse(reuse);
        // The worker processes the ingested data, while the web application serves the UI and the APIs.
        // Its health check verifies that it reaches PostgreSQL and Redis, so that it doesn't fail unnoticed.
        GenericContainer<?> worker = new GenericContainer<>(workerImage)
                .withNetwork(network)
                .withExposedPorts(WORKER_HTTP_PORT)
                .waitingFor(Wait.forHttp("/api/health").forPort(WORKER_HTTP_PORT).forStatusCode(200)
                        .withStartupTimeout(startupTimeout))
                .withReuse(reuse);
        dependencies = List.of(worker, postgres, clickHouse, redis, floci);

        boolean started = false;
        try {
            // Waits for all of them to start or fail, unlike Startables.deepStart(), which fails as soon as one fails.
            // Otherwise, the ones still starting would be left running, since stopping a container still being
            // created does nothing.
            CompletableFuture.allOf(Stream.of(postgres, clickHouse, redis, floci)
                    .map(Startables::deepStart)
                    .toArray(CompletableFuture[]::new))
                    .join();
            createBucket(floci);
            configureLangfuseEnvironment(postgres, clickHouse, floci, aliasSuffix);
            getEnvMap().forEach(worker::withEnv);

            super.start();
            // The worker initializes data in PostgreSQL, so it starts once Langfuse has run the database migrations.
            worker.start();
            started = true;
        } catch (CompletionException ex) {
            // The containers started together report their failure wrapped in a CompletionException.
            throw (ex.getCause() instanceof RuntimeException cause) ? cause : ex;
        } finally {
            if (!started) {
                // Nothing else stops the containers Langfuse needs when it fails to start, whatever the failure.
                stop();
            }
        }
    }

    /**
     * Stops Langfuse and the containers it needs, and removes the network created for them, if any.
     */
    @Override
    public void stop() {
        try {
            super.stop();
        } finally {
            try {
                dependencies.forEach(GenericContainer::stop);
            } finally {
                dependencies = List.of();
                defaultEnvNames.forEach(getEnvMap()::remove);
                defaultEnvNames.clear();
                if (privateNetwork != null) {
                    privateNetwork.close();
                    privateNetwork = null;
                    setNetwork(null);
                }
            }
        }
    }

    /**
     * Returns the URL of the Langfuse UI and APIs.
     */
    public String getLangfuseUrl() {
        return "http://" + getHost() + ":" + getHttpPort();
    }

    /**
     * Returns the host port mapped to {@link #HTTP_PORT}.
     */
    public Integer getHttpPort() {
        return getMappedPort(HTTP_PORT);
    }

    /**
     * Returns the base URL of the OTLP/HTTP endpoint, to which the path {@code /v1/traces} is appended.
     * Traces are the only signal Langfuse accepts.
     * <p>
     * The Langfuse server closes plaintext HTTP connections that request an upgrade to HTTP/2 (h2c),
     * as the JDK HTTP client does by default, so the requests must use HTTP/1.1.
     */
    public String getOtlpHttpUrl() {
        return getLangfuseUrl() + OTLP_PATH;
    }

    /**
     * Returns the public API key of the Langfuse project.
     */
    public String getPublicKey() {
        return getEnvMap().getOrDefault("LANGFUSE_INIT_PROJECT_PUBLIC_KEY", DEFAULT_PUBLIC_KEY);
    }

    /**
     * Returns the secret API key of the Langfuse project.
     */
    public String getSecretKey() {
        return getEnvMap().getOrDefault("LANGFUSE_INIT_PROJECT_SECRET_KEY", DEFAULT_SECRET_KEY);
    }

    /**
     * Returns the value of the {@code Authorization} header for the Langfuse public API, including OTLP.
     */
    public String getBasicAuthHeader() {
        String credentials = getPublicKey() + ":" + getSecretKey();
        return "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Returns the image of the worker: the one set explicitly, otherwise the image of Langfuse
     * with {@code -worker} appended to its name and the same version.
     */
    private DockerImageName resolveWorkerImageName() {
        if (workerImageName != null) {
            return workerImageName;
        }
        String version = langfuseImageName.getVersionPart();
        if (version.startsWith("sha256:")) {
            throw new IllegalStateException("The Langfuse image %s is pinned by digest, so the image of the worker can't be derived from it. Set it via withWorkerImage()."
                    .formatted(langfuseImageName));
        }
        return DockerImageName.parse(langfuseImageName.getUnversionedPart() + "-worker").withTag(version);
    }

    /**
     * Configures the environment shared by the Langfuse web application and worker.
     * User-provided values take precedence.
     */
    private void configureLangfuseEnvironment(PostgreSQLContainer postgres, ClickHouseContainer clickHouse,
            FlociContainer floci, String aliasSuffix) {
        putDefaultEnv("TELEMETRY_ENABLED", "false");
        // Langfuse waits 15 seconds by default before processing the ingested events.
        // A shorter delay makes the telemetry data visible right away during development and testing.
        putDefaultEnv("LANGFUSE_INGESTION_QUEUE_DELAY_MS", "1000");
        putDefaultEnv("NEXTAUTH_URL", "http://localhost:" + HTTP_PORT);
        putDefaultEnv("NEXTAUTH_SECRET", "arconia");
        putDefaultEnv("SALT", "arconia");
        putDefaultEnv("ENCRYPTION_KEY", "0".repeat(64));

        putDefaultEnv("DATABASE_URL", "postgresql://%s:%s@%s:5432/%s".formatted(postgres.getUsername(),
                postgres.getPassword(), POSTGRES_NETWORK_ALIAS + aliasSuffix, postgres.getDatabaseName()));

        putDefaultEnv("CLICKHOUSE_MIGRATION_URL", "clickhouse://%s:9000".formatted(CLICKHOUSE_NETWORK_ALIAS + aliasSuffix));
        putDefaultEnv("CLICKHOUSE_URL", "http://%s:8123".formatted(CLICKHOUSE_NETWORK_ALIAS + aliasSuffix));
        putDefaultEnv("CLICKHOUSE_USER", clickHouse.getUsername());
        putDefaultEnv("CLICKHOUSE_PASSWORD", clickHouse.getPassword());
        putDefaultEnv("CLICKHOUSE_CLUSTER_ENABLED", "false");

        putDefaultEnv("REDIS_HOST", REDIS_NETWORK_ALIAS + aliasSuffix);
        putDefaultEnv("REDIS_PORT", String.valueOf(RedisContainer.REDIS_PORT));

        String s3Endpoint = "http://%s:%d".formatted(FLOCI_NETWORK_ALIAS + aliasSuffix, FlociContainer.PORT);
        for (String prefix : List.of("LANGFUSE_S3_EVENT_UPLOAD", "LANGFUSE_S3_MEDIA_UPLOAD")) {
            putDefaultEnv(prefix + "_BUCKET", BUCKET_NAME);
            putDefaultEnv(prefix + "_REGION", floci.getRegion());
            putDefaultEnv(prefix + "_ACCESS_KEY_ID", floci.getAccessKey());
            putDefaultEnv(prefix + "_SECRET_ACCESS_KEY", floci.getSecretKey());
            putDefaultEnv(prefix + "_FORCE_PATH_STYLE", "true");
        }
        putDefaultEnv("LANGFUSE_S3_EVENT_UPLOAD_ENDPOINT", s3Endpoint);
        // Media is uploaded and downloaded from the host via presigned URLs, built with the external endpoint,
        // while Langfuse itself reaches the storage via the internal endpoint.
        putDefaultEnv("LANGFUSE_S3_MEDIA_UPLOAD_ENDPOINT",
                "http://%s:%d".formatted(floci.getHost(), floci.getMappedPort(FlociContainer.PORT)));
        putDefaultEnv("LANGFUSE_S3_MEDIA_UPLOAD_INTERNAL_ENDPOINT", s3Endpoint);
        putDefaultEnv("LANGFUSE_S3_EVENT_UPLOAD_PREFIX", "events/");
        putDefaultEnv("LANGFUSE_S3_MEDIA_UPLOAD_PREFIX", "media/");

        putDefaultEnv("LANGFUSE_INIT_ORG_ID", "arconia");
        putDefaultEnv("LANGFUSE_INIT_ORG_NAME", "Arconia");
        putDefaultEnv("LANGFUSE_INIT_PROJECT_ID", "arconia");
        putDefaultEnv("LANGFUSE_INIT_PROJECT_NAME", "Arconia");
        putDefaultEnv("LANGFUSE_INIT_PROJECT_PUBLIC_KEY", DEFAULT_PUBLIC_KEY);
        putDefaultEnv("LANGFUSE_INIT_PROJECT_SECRET_KEY", DEFAULT_SECRET_KEY);
        putDefaultEnv("LANGFUSE_INIT_USER_EMAIL", DEFAULT_USER_EMAIL);
        putDefaultEnv("LANGFUSE_INIT_USER_NAME", "Arconia");
        putDefaultEnv("LANGFUSE_INIT_USER_PASSWORD", DEFAULT_USER_PASSWORD);
    }

    /**
     * Sets the environment variable unless the user has set it, and remembers it as a default,
     * so that it's removed when the container stops and computed again when it starts.
     */
    private void putDefaultEnv(String name, String value) {
        if (getEnvMap().putIfAbsent(name, value) == null) {
            defaultEnvNames.add(name);
        }
    }

    /**
     * Creates the bucket Langfuse stores events and media in, since Langfuse doesn't create it.
     * Floci accepts unsigned requests by default.
     */
    private static void createBucket(FlociContainer floci) {
        URI bucketUri = URI.create("http://%s:%d/%s".formatted(floci.getHost(), floci.getMappedPort(FlociContainer.PORT), BUCKET_NAME));
        HttpRequest request = HttpRequest.newBuilder(bucketUri)
                .PUT(HttpRequest.BodyPublishers.noBody())
                .timeout(BUCKET_CREATION_TIMEOUT)
                .build();
        HttpResponse<String> response;
        try (HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(CONNECT_TIMEOUT)
                .build()) {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while creating the Langfuse bucket in Floci", ex);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to create the Langfuse bucket in Floci", ex);
        }
        // A bucket kept from an earlier run, as with a reused Floci container, is answered with 409.
        if (response.statusCode() >= 300 && response.statusCode() != 409) {
            throw new IllegalStateException("Failed to create the Langfuse bucket in Floci (HTTP %d): %s"
                    .formatted(response.statusCode(), response.body()));
        }
    }

    // Finds the named Docker network if it already exists, otherwise creates it.
    // Using a named network in reuse mode gives a stable Docker UUID so the container hash
    // stays the same across JVM restarts and Testcontainers can recognise the existing container.
    private static Network resolveNamedNetwork() {
        DockerClient client = DockerClientFactory.lazyClient();
        String id = findNamedNetwork(client).orElseGet(() -> {
            try {
                return client.createNetworkCmd()
                        .withName(REUSE_NETWORK_NAME)
                        .withDriver("bridge")
                        .withCheckDuplicate(true)
                        .exec()
                        .getId();
            } catch (ConflictException ex) {
                // Another application created it in the meantime.
                return findNamedNetwork(client).orElseThrow(() -> ex);
            }
        });
        return new ExistingDockerNetwork(id);
    }

    private static Optional<String> findNamedNetwork(DockerClient client) {
        return client.listNetworksCmd()
                .withNameFilter(REUSE_NETWORK_NAME)
                .exec()
                .stream()
                .filter(n -> REUSE_NETWORK_NAME.equals(n.getName()))
                .findFirst()
                .map(n -> n.getId());
    }

    private record ExistingDockerNetwork(String id) implements Network {
        @Override
        public String getId() {
            return id;
        }

        @Override
        public void close() {}
    }

}
