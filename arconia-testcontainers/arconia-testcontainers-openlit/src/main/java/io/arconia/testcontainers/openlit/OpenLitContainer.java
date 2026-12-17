package io.arconia.testcontainers.openlit;

import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.exception.ConflictException;

import org.jspecify.annotations.Nullable;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.clickhouse.ClickHouseContainer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.containers.wait.strategy.WaitAllStrategy;
import org.testcontainers.utility.Base58;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.TestcontainersConfiguration;

/**
 * A {@link GenericContainer} for OpenLIT.
 * <p>
 * Manages an internal ClickHouse container, which OpenLIT uses as its backend database.
 * The ClickHouse container is started before OpenLIT and stopped together with it.
 * <p>
 * OpenLIT starts with its telemetry turned off and signs in automatically with its demo account, unless the
 * {@code TELEMETRY_ENABLED} and {@code DEMO_ACCOUNT_EMAIL} environment variables are set.
 * <p>
 * If a network is set on this container via {@link #withNetwork(Network)} before starting,
 * both OpenLIT and its ClickHouse instance join that network. Otherwise, a private
 * network is created automatically, and it's removed when the container is stopped.
 * When they're reused via {@link #withReuse(boolean)}, which also needs reuse enabled in the Testcontainers
 * configuration, they join the {@code arconia-openlit} network instead, which stays after the containers stop
 * so that they find it again on the next run.
 */
public class OpenLitContainer extends GenericContainer<OpenLitContainer> {

    private static final DockerImageName DEFAULT_IMAGE_NAME = DockerImageName.parse("ghcr.io/openlit/openlit");

    private static final DockerImageName DEFAULT_CLICKHOUSE_IMAGE_NAME =
            DockerImageName.parse("clickhouse/clickhouse-server");

    private static final String CLICKHOUSE_NETWORK_ALIAS = "openlit-clickhouse";

    private static final Duration DEFAULT_STARTUP_TIMEOUT = Duration.ofMinutes(2);

    // Named network used in reuse mode so the Docker network UUID is stable across JVM restarts,
    // keeping the container hash deterministic and allowing Testcontainers to find the existing container.
    private static final String REUSE_NETWORK_NAME = "arconia-openlit";

    /**
     * Port of the OpenLIT UI.
     */
    public static final int UI_PORT = 3000;

    /**
     * Port of the OTLP/gRPC endpoint.
     */
    public static final int OTLP_GRPC_PORT = 4317;

    /**
     * Port of the OTLP/HTTP endpoints.
     */
    public static final int OTLP_HTTP_PORT = 4318;

    private DockerImageName clickHouseImageName = DEFAULT_CLICKHOUSE_IMAGE_NAME;

    private @Nullable ClickHouseContainer clickHouseContainer;

    private @Nullable Network privateNetwork;

    private Duration startupTimeout = DEFAULT_STARTUP_TIMEOUT;

    // Outside reuse, the supporting containers get aliases of their own, so that several instances can share
    // a network. It's drawn once, so that the defaults set from it stay valid when the same instance restarts.
    private final String instanceAliasSuffix = "-" + Base58.randomString(6).toLowerCase(Locale.ROOT);

    /**
     * Creates a container for the given OpenLIT image, compatible with {@code ghcr.io/openlit/openlit}.
     */
    public OpenLitContainer(DockerImageName imageName) {
        super(imageName);
        imageName.assertCompatibleWith(DEFAULT_IMAGE_NAME);
        addExposedPorts(UI_PORT, OTLP_GRPC_PORT, OTLP_HTTP_PORT);
        // ClickHouse initialization and the Next.js startup make OpenLIT slow to come up.
        // The OTLP receiver is checked explicitly because a custom wait strategy replaces the default
        // port check. It serves both OTLP protocols from one process. An HTTP check is used instead of
        // a port check because the latter aborts on any transient Docker API error.
        this.waitingFor(new WaitAllStrategy()
                .withStrategy(Wait.forHttp("/").forPort(UI_PORT).forStatusCodeMatching(sc -> sc < 500))
                .withStrategy(Wait.forHttp("/health").forPort(OTLP_HTTP_PORT).forStatusCode(200))
                .withStartupTimeout(DEFAULT_STARTUP_TIMEOUT));
    }

    /**
     * Creates a container for the given OpenLIT image, compatible with {@code ghcr.io/openlit/openlit}.
     */
    public OpenLitContainer(String imageName) {
        this(DockerImageName.parse(imageName));
    }

    /**
     * Sets how long to wait for ClickHouse to start, and then for OpenLIT.
     */
    @Override
    public OpenLitContainer withStartupTimeout(Duration startupTimeout) {
        this.startupTimeout = startupTimeout;
        return super.withStartupTimeout(startupTimeout);
    }

    /**
     * Sets the image of ClickHouse, compatible with {@code clickhouse/clickhouse-server}.
     */
    public OpenLitContainer withClickHouseImage(DockerImageName imageName) {
        this.clickHouseImageName = imageName.asCompatibleSubstituteFor(DEFAULT_CLICKHOUSE_IMAGE_NAME);
        return self();
    }

    /**
     * Sets the image of ClickHouse, compatible with {@code clickhouse/clickhouse-server}.
     */
    public OpenLitContainer withClickHouseImage(String imageName) {
        return withClickHouseImage(DockerImageName.parse(imageName));
    }

    /**
     * Starts ClickHouse, then OpenLIT. If OpenLIT fails to start, ClickHouse is stopped.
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

        ClickHouseContainer clickHouse = new ClickHouseContainer(clickHouseImageName)
                .withNetwork(network)
                .withNetworkAliases(CLICKHOUSE_NETWORK_ALIAS + aliasSuffix)
                .withStartupTimeout(startupTimeout)
                .withReuse(reuse);
        configureOpenLit(clickHouse, aliasSuffix);
        clickHouseContainer = clickHouse;

        boolean started = false;
        try {
            clickHouse.start();
            super.start();
            started = true;
        } finally {
            if (!started) {
                // Nothing else stops the ClickHouse container when OpenLIT fails to start, whatever the failure.
                stop();
            }
        }
    }

    /**
     * Stops OpenLIT and its ClickHouse container, and removes the network created for them, if any.
     */
    @Override
    public void stop() {
        try {
            super.stop();
        } finally {
            try {
                if (clickHouseContainer != null) {
                    clickHouseContainer.stop();
                }
            } finally {
                clickHouseContainer = null;
                if (privateNetwork != null) {
                    privateNetwork.close();
                    privateNetwork = null;
                    setNetwork(null);
                }
            }
        }
    }

    /**
     * Configures OpenLIT to connect to the given ClickHouse container. User-provided values take precedence.
     */
    private void configureOpenLit(ClickHouseContainer clickHouse, String aliasSuffix) {
        Map<String, String> env = getEnvMap();

        env.putIfAbsent("TELEMETRY_ENABLED", "false");

        // Sets the host address of the ClickHouse server for OpenLIT to connect.
        env.putIfAbsent("INIT_DB_HOST", CLICKHOUSE_NETWORK_ALIAS + aliasSuffix);
        // Sets the port on which ClickHouse listens.
        env.putIfAbsent("INIT_DB_PORT", "8123");
        // Sets the name of the database in Clickhouse to be used by OpenLIT.
        env.putIfAbsent("INIT_DB_DATABASE", clickHouse.getDatabaseName());
        // Sets the username for authenticating with ClickHouse.
        env.putIfAbsent("INIT_DB_USERNAME", clickHouse.getUsername());
        // Sets the password for authenticating with ClickHouse.
        env.putIfAbsent("INIT_DB_PASSWORD", clickHouse.getPassword());

        // Sets the location where SQLITE data is stored.
        env.putIfAbsent("SQLITE_DATABASE_URL", "file:/app/client/data/data.db");
        // Merged into the existing mapping, since setting it replaces any tmpfs configured by the user.
        Map<String, String> tmpFs = new HashMap<>();
        if (getTmpFsMapping() != null) {
            tmpFs.putAll(getTmpFsMapping());
        }
        tmpFs.putIfAbsent("/app/client/data", "rw");
        this.withTmpFs(tmpFs);

        // Demo account created by the OpenLIT seed, used for automatic sign-in.
        env.putIfAbsent("DEMO_ACCOUNT_EMAIL", "user@openlit.io");
        env.putIfAbsent("DEMO_ACCOUNT_PASSWORD", "openlituser");
    }

    /**
     * Returns the URL of the OpenLIT UI.
     */
    public String getOpenLitUrl() {
        return "http://" + getHost() + ":" + getUiPort();
    }

    /**
     * Returns the host port mapped to {@link #UI_PORT}.
     */
    public Integer getUiPort() {
        return getMappedPort(UI_PORT);
    }

    /**
     * Returns the host port mapped to {@link #OTLP_GRPC_PORT}.
     */
    public Integer getOtlpGrpcPort() {
        return getMappedPort(OTLP_GRPC_PORT);
    }

    /**
     * Returns the host port mapped to {@link #OTLP_HTTP_PORT}.
     */
    public Integer getOtlpHttpPort() {
        return getMappedPort(OTLP_HTTP_PORT);
    }

    /**
     * Returns the URL of the OTLP/gRPC endpoint.
     */
    public String getOtlpGrpcUrl() {
        return "http://" + getHost() + ":" + getOtlpGrpcPort();
    }

    /**
     * Returns the base URL of the OTLP/HTTP endpoints, to which the path of each signal is appended, such as {@code /v1/traces}.
     */
    public String getOtlpHttpUrl() {
        return "http://" + getHost() + ":" + getOtlpHttpPort();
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
