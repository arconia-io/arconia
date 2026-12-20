package io.arconia.dev.services.floci.aws;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.github.dockerjava.api.command.CreateContainerCmd;
import com.github.dockerjava.api.model.HostConfig;

import io.floci.testcontainers.FlociContainer;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.testcontainers.utility.DockerImageName;

import io.arconia.dev.services.api.config.ReuseStrategy;
import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.container.ContainerConfigurer;
import io.arconia.dev.services.core.registration.DevServiceCategories;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.floci.aws.FlociAwsDevServicesAutoConfiguration.FlociAwsDevServicesRegistrar;

/**
 * Auto-configuration for Floci AWS Dev Services.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("floci-aws")
@EnableConfigurationProperties(FlociAwsDevServicesProperties.class)
@Import(FlociAwsDevServicesRegistrar.class)
public final class FlociAwsDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "floci-aws";

    static final String COMPATIBLE_IMAGE_NAME = "floci/floci";

    static final String UI_PATH = "/_floci/ui";

    /**
     * The environment variable setting the host port Floci publishes its web console on.
     */
    static final String UI_PORT_ENVIRONMENT_VARIABLE = "FLOCI_SERVICES_UI_PORT";

    /**
     * The Spring Cloud AWS property turning on path-style access for all its S3 clients.
     */
    static final String S3_PATH_STYLE_PROPERTY = "spring.cloud.aws.s3.path-style-access-enabled";

    /**
     * Floci runs the scripts in this directory, in the order of their names, once it's ready.
     */
    static final String INIT_SCRIPTS_DIRECTORY = "/etc/floci/init/ready.d/";

    /**
     * The suffix of the image variant that comes with the AWS CLI and boto3 for the init scripts.
     */
    static final String COMPAT_TAG_SUFFIX = "-compat";

    private static final List<String> INIT_SCRIPT_EXTENSIONS = List.of(".sh", ".py");

    private static final int INIT_SCRIPT_FILE_MODE = 0644;

    private static final String DOCKER_SOCKET_PATH = "/var/run/docker.sock";

    private static final String SELINUX_LABEL_DISABLED = "label=disable";

    static FlociContainer createContainer(FlociAwsDevServicesProperties properties) {
        var container = new FlociContainer(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME))
                .withCreateContainerCmdModifier(FlociAwsDevServicesAutoConfiguration::disableSelinuxLabelsWithDockerSocket);
        enableSelectedServices(container, properties.getServices());
        int uiPort = properties.getUiPort();
        // Testcontainers only reuses a container with the same environment, which a random port would change on every run.
        if (uiPort == 0 && properties.getReuseStrategy() != ReuseStrategy.TESTCONTAINERS) {
            uiPort = findAvailablePort();
        }
        if (uiPort != 0) {
            container.withEnv(UI_PORT_ENVIRONMENT_VARIABLE, String.valueOf(uiPort));
        }
        List<String> initScriptPaths = properties.getInitScriptPaths();
        for (int i = 0; i < initScriptPaths.size(); i++) {
            String initScriptPath = initScriptPaths.get(i);
            container.withCopyFileToContainer(ContainerConfigurer.resolveMountableFile(initScriptPath, INIT_SCRIPT_FILE_MODE),
                    initScriptContainerPath(i, initScriptPath));
        }
        return container;
    }

    /**
     * Enable only the given AWS services, or keep them all enabled when there are none. Floci
     * starts its web console through the socket of the container runtime, which the Floci module
     * only mounts when one of the enabled services needs it, so it's mounted here explicitly.
     */
    private static void enableSelectedServices(FlociContainer container, List<FlociAwsService> services) {
        if (services.isEmpty()) {
            return;
        }
        container.disableAllServices().withDockerSocket(true);
        services.forEach(service -> service.enable(container));
    }

    /**
     * Find a host port for the web console, which Floci otherwise publishes on the same port for
     * every container, so that only one console could run at a time. Floci can't choose the port
     * itself: when it runs in a container and the port is 0, the console starts on a random port,
     * but Floci doesn't find out which one and never takes the browser to it.
     */
    private static int findAvailablePort() {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not find an available port for the Floci UI", ex);
        }
    }

    /**
     * The path of an init script in the container. Its position in the list prefixes its name,
     * so that Floci, which runs the scripts in the order of their names, runs them in the order
     * they are declared, and two scripts with the same name don't overwrite each other.
     */
    static String initScriptContainerPath(int index, String initScriptPath) {
        return INIT_SCRIPTS_DIRECTORY + "%02d-%s".formatted(index + 1, StringUtils.getFilename(initScriptPath));
    }

    /**
     * Check that Floci can run every init script, since it silently skips a file of a type it
     * doesn't know.
     */
    static void validateInitScripts(List<String> initScriptPaths) {
        for (String initScriptPath : initScriptPaths) {
            if (INIT_SCRIPT_EXTENSIONS.stream().noneMatch(initScriptPath::endsWith)) {
                throw new IllegalArgumentException(
                        "Init script '%s' of the Floci AWS Dev Service is neither a shell script (.sh) nor a Python script (.py)"
                                .formatted(initScriptPath));
            }
        }
    }

    /**
     * Disable the SELinux label separation of the container when the socket of the container
     * runtime is mounted into it. On a host enforcing SELinux, such as a Podman machine, a
     * confined container is denied access to the socket, and Floci then fails to start the
     * containers it runs its console and services like Lambda in. The option has no effect on
     * a host without SELinux.
     * <p>
     * To be removed when the Floci module does it:
     * https://github.com/floci-io/testcontainers-floci/issues/543
     */
    static void disableSelinuxLabelsWithDockerSocket(CreateContainerCmd command) {
        HostConfig hostConfig = command.getHostConfig();
        if (hostConfig == null || hostConfig.getBinds() == null) {
            return;
        }
        boolean dockerSocketMounted = Arrays.stream(hostConfig.getBinds())
                .anyMatch(bind -> DOCKER_SOCKET_PATH.equals(bind.getVolume().getPath()));
        if (!dockerSocketMounted) {
            return;
        }
        List<String> securityOptions = new ArrayList<>();
        if (hostConfig.getSecurityOpts() != null) {
            securityOptions.addAll(hostConfig.getSecurityOpts());
        }
        if (!securityOptions.contains(SELINUX_LABEL_DISABLED)) {
            securityOptions.add(SELINUX_LABEL_DISABLED);
        }
        hostConfig.withSecurityOpts(securityOptions);
    }

    static class FlociAwsDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var initScriptPaths = bindProperties(FlociAwsDevServicesProperties.class)
                    .getInitScriptPaths();
            if (!initScriptPaths.isEmpty()) {
                validateInitScripts(initScriptPaths);
                // The init scripts need the AWS CLI or boto3, which only the compat image comes with.
                setDefaultProperty(FlociAwsDevServicesProperties.CONFIG_PREFIX + ".image-name",
                        new FlociAwsDevServicesProperties().getImageName() + COMPAT_TAG_SUFFIX);
            }

            var properties = bindProperties(FlociAwsDevServicesProperties.class);
            Assert.isTrue(properties.getUiPort() >= 0 && properties.getUiPort() <= 65535,
                    () -> "The 'ui-port' property of the Floci AWS Dev Service must be between 0 and 65535, but was: " + properties.getUiPort());

            // Floci serves every bucket from a single endpoint, so the S3 clients of Spring Cloud AWS
            // use path-style access, unless the application configures otherwise.
            setDefaultProperty(S3_PATH_STYLE_PROPERTY, true);

            registry.registerDevService(service -> service
                    .name(SERVICE_NAME)
                    .title("Floci AWS")
                    .description("Free and open-source local AWS emulator for developing and testing cloud applications.")
                    .icon("cloud-cog")
                    .category(DevServiceCategories.AWS)
                    .properties(properties)
                    .container(FlociContainer.class, () -> createContainer(properties))
                    .port(FlociContainer.PORT)
                    // Floci starts its web console in a container of its own on the first request to this path.
                    .link("Floci UI", FlociContainer.PORT, UI_PATH));
        }

    }

}
