package io.arconia.testcontainers.unleash;

import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.exception.ConflictException;

import org.jspecify.annotations.Nullable;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.Base58;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;
import org.testcontainers.utility.TestcontainersConfiguration;

/**
 * A {@link GenericContainer} for Unleash.
 * <p>
 * Manages an internal PostgreSQL container, which Unleash uses as its database.
 * The PostgreSQL container is started before Unleash and stopped together with it.
 * <p>
 * Unleash starts without authentication, so its API needs no token and its UI no sign-in,
 * and with its version check and telemetry turned off, unless the {@code AUTH_TYPE},
 * {@code CHECK_VERSION}, and {@code SEND_TELEMETRY} environment variables are set.
 * <p>
 * Feature flags can be created at startup from a file, set via {@link #withImportFile(MountableFile)}.
 * <p>
 * If a network is set on this container via {@link #withNetwork(Network)} before starting,
 * both Unleash and its PostgreSQL instance join that network. Otherwise, a private
 * network is created automatically, and it's removed when the container is stopped.
 * When they're reused via {@link #withReuse(boolean)}, which also needs reuse enabled in the Testcontainers
 * configuration, they join the {@code arconia-unleash} network instead, which stays after the containers stop
 * so that they find it again on the next run.
 */
public class UnleashContainer extends GenericContainer<UnleashContainer> {

    private static final DockerImageName DEFAULT_IMAGE_NAME = DockerImageName.parse("unleashorg/unleash-server");

    private static final DockerImageName DEFAULT_POSTGRES_IMAGE_NAME = DockerImageName.parse("postgres");

    private static final String POSTGRES_NETWORK_ALIAS = "unleash-postgres";

    private static final Duration DEFAULT_STARTUP_TIMEOUT = Duration.ofMinutes(2);

    private static final String IMPORT_FILE_PATH = "/tmp/arconia-unleash-import.json";

    // Unleash runs as a user that doesn't own the copied file, so the file must be readable by others.
    private static final int IMPORT_FILE_MODE = 0644;

    // Named network used in reuse mode so the Docker network UUID is stable across JVM restarts,
    // keeping the container hash deterministic and allowing Testcontainers to find the existing container.
    private static final String REUSE_NETWORK_NAME = "arconia-unleash";

    /**
     * Port of the Unleash UI and API.
     */
    public static final int HTTP_PORT = 4242;

    private DockerImageName postgresImageName = DEFAULT_POSTGRES_IMAGE_NAME;

    private @Nullable PostgreSQLContainer postgresContainer;

    private @Nullable Network privateNetwork;

    private Duration startupTimeout = DEFAULT_STARTUP_TIMEOUT;

    // Outside reuse, the supporting containers get aliases of their own, so that several instances can share
    // a network. It's drawn once, so that the defaults set from it stay valid when the same instance restarts.
    private final String instanceAliasSuffix = "-" + Base58.randomString(6).toLowerCase(Locale.ROOT);

    /**
     * Creates a container for the given Unleash image, compatible with {@code unleashorg/unleash-server}.
     */
    public UnleashContainer(DockerImageName imageName) {
        super(imageName);
        imageName.assertCompatibleWith(DEFAULT_IMAGE_NAME);
        addExposedPorts(HTTP_PORT);
        // Unleash answers on its health endpoint once it has run its database migrations.
        this.waitingFor(Wait.forHttp("/health").forPort(HTTP_PORT).forStatusCode(200)
                .withStartupTimeout(DEFAULT_STARTUP_TIMEOUT));
    }

    /**
     * Creates a container for the given Unleash image, compatible with {@code unleashorg/unleash-server}.
     */
    public UnleashContainer(String imageName) {
        this(DockerImageName.parse(imageName));
    }

    /**
     * Sets how long to wait for PostgreSQL to start, and then for Unleash.
     */
    @Override
    public UnleashContainer withStartupTimeout(Duration startupTimeout) {
        this.startupTimeout = startupTimeout;
        return super.withStartupTimeout(startupTimeout);
    }

    /**
     * Sets the image of PostgreSQL, compatible with {@code postgres}.
     */
    public UnleashContainer withPostgresImage(DockerImageName imageName) {
        this.postgresImageName = imageName.asCompatibleSubstituteFor(DEFAULT_POSTGRES_IMAGE_NAME);
        return self();
    }

    /**
     * Sets the image of PostgreSQL, compatible with {@code postgres}.
     */
    public UnleashContainer withPostgresImage(String imageName) {
        return withPostgresImage(DockerImageName.parse(imageName));
    }

    /**
     * Sets a file with feature flags for Unleash to create at startup, in the format that
     * Unleash exports them. They are created in the {@code development} environment, which
     * is the one Unleash serves to applications when it runs without authentication, and
     * in the {@code default} project. The file is made readable by Unleash, whatever its own
     * permissions.
     */
    public UnleashContainer withImportFile(MountableFile file) {
        withCopyFileToContainer(MountableFile.forHostPath(file.getResolvedPath(), IMPORT_FILE_MODE), IMPORT_FILE_PATH);
        return withEnv("IMPORT_FILE", IMPORT_FILE_PATH);
    }

    /**
     * Starts PostgreSQL, then Unleash. If Unleash fails to start, PostgreSQL is stopped.
     */
    @Override
    public void start() {
        if (getContainerId() != null) {
            return;
        }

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

        PostgreSQLContainer postgres = new PostgreSQLContainer(postgresImageName)
                .withNetwork(network)
                .withNetworkAliases(POSTGRES_NETWORK_ALIAS + aliasSuffix)
                .withStartupTimeout(startupTimeout)
                .withReuse(reuse);
        configureUnleash(postgres, aliasSuffix);
        postgresContainer = postgres;

        boolean started = false;
        try {
            postgres.start();
            super.start();
            started = true;
        } finally {
            if (!started) {
                // Nothing else stops the PostgreSQL container when Unleash fails to start, whatever the failure.
                stop();
            }
        }
    }

    /**
     * Stops Unleash and its PostgreSQL container, and removes the network created for them, if any.
     */
    @Override
    public void stop() {
        try {
            super.stop();
        } finally {
            try {
                if (postgresContainer != null) {
                    postgresContainer.stop();
                }
            } finally {
                postgresContainer = null;
                if (privateNetwork != null) {
                    privateNetwork.close();
                    privateNetwork = null;
                    setNetwork(null);
                }
            }
        }
    }

    /**
     * Configures Unleash to connect to the given PostgreSQL container. User-provided values take precedence.
     */
    private void configureUnleash(PostgreSQLContainer postgres, String aliasSuffix) {
        Map<String, String> env = getEnvMap();

        env.putIfAbsent("DATABASE_URL", "postgres://%s:%s@%s:5432/%s".formatted(postgres.getUsername(), postgres.getPassword(),
                POSTGRES_NETWORK_ALIAS + aliasSuffix, postgres.getDatabaseName()));
        env.putIfAbsent("DATABASE_SSL", "false");

        // No authentication: the API needs no token and the UI no sign-in.
        env.putIfAbsent("AUTH_TYPE", "none");

        env.putIfAbsent("CHECK_VERSION", "false");
        env.putIfAbsent("SEND_TELEMETRY", "false");
    }

    /**
     * Returns the URL of the Unleash UI.
     */
    public String getUnleashUrl() {
        return "http://" + getHost() + ":" + getHttpPort();
    }

    /**
     * Returns the URL of the Unleash API, which applications connect to.
     */
    public String getApiUrl() {
        return getUnleashUrl() + "/api";
    }

    /**
     * Returns the host port mapped to {@link #HTTP_PORT}.
     */
    public Integer getHttpPort() {
        return getMappedPort(HTTP_PORT);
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
