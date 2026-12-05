package io.arconia.dev.services.neo4j;

import java.net.HttpURLConnection;

import com.github.dockerjava.api.command.InspectContainerResponse;

import org.springframework.util.StringUtils;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.containers.wait.strategy.WaitAllStrategy;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.neo4j.Neo4jContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * A {@link Neo4jContainer} configured for use with Arconia Dev Services.
 * <p>
 * Neo4j tells its clients which Bolt address to connect to, and Neo4j Browser follows it.
 * By default, that's the Bolt port inside the container, which isn't the one mapped to the
 * host. Since the mapped port is known only once the container is running, a script waits
 * for it before Neo4j starts and sets it as the advertised Bolt address.
 */
final class ArconiaNeo4jContainer extends Neo4jContainer {

    static final String COMPATIBLE_IMAGE_NAME = "neo4j";

    static final String USERNAME = "neo4j";

    static final int BOLT_PORT = 7687;

    static final int HTTP_PORT = 7474;

    static final String BOLT_READY_REGEX = ".*Bolt enabled on .*:%d\\.\n".formatted(BOLT_PORT);

    private static final String EXTENSION_SCRIPT_PATH = "/arconia-neo4j-extension.sh";

    private static final String BOLT_ADDRESS_PATH = "/arconia-neo4j-bolt-address";

    /**
     * The Neo4j image runs the script set in {@code EXTENSION_SCRIPT} right before starting
     * the server, after writing its own settings. The script replaces any earlier value,
     * since Neo4j fails on a setting declared twice, as would happen on a container restart.
     */
    private static final String EXTENSION_SCRIPT = """
            while [ ! -f %1$s ]; do sleep 0.1; done
            sed --in-place '/^server.bolt.advertised_address=/d' "${NEO4J_HOME}/conf/neo4j.conf"
            echo "server.bolt.advertised_address=$(cat %1$s)" >> "${NEO4J_HOME}/conf/neo4j.conf"
            """.formatted(BOLT_ADDRESS_PATH);

    ArconiaNeo4jContainer(Neo4jDevServicesProperties properties) {
        super(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME));
        // Testcontainers turns authentication off for a null password. Passing null rather than
        // an empty one avoids its warning about a password too short for Neo4j.
        this.withAdminPassword(StringUtils.hasLength(properties.getPassword()) ? properties.getPassword() : null);
        this.withCopyToContainer(Transferable.of(EXTENSION_SCRIPT), EXTENSION_SCRIPT_PATH);
        this.withEnv("EXTENSION_SCRIPT", EXTENSION_SCRIPT_PATH);
        // Neo4jContainer waits on wait strategy instances shared across all Neo4j containers,
        // so when we customize the startup timeout, it would be applied to all of them.
        // Hence, we provide equivalent wait strategies of our own.
        this.waitingFor(new WaitAllStrategy()
                .withStrategy(Wait.forLogMessage(BOLT_READY_REGEX, 1))
                .withStrategy(Wait.forHttp("/").forPort(HTTP_PORT).forStatusCode(HttpURLConnection.HTTP_OK)));
    }

    @Override
    protected void containerIsStarting(InspectContainerResponse containerInfo, boolean reused) {
        super.containerIsStarting(containerInfo, reused);
        // A reused container is already running with the address it got when it first started.
        if (!reused) {
            copyFileToContainer(Transferable.of("%s:%d".formatted(getHost(), getMappedPort(BOLT_PORT))), BOLT_ADDRESS_PATH);
        }
    }

}
