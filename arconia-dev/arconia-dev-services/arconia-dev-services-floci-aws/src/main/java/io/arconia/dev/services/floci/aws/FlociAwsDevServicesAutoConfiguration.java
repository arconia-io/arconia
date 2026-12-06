package io.arconia.dev.services.floci.aws;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.github.dockerjava.api.command.CreateContainerCmd;
import com.github.dockerjava.api.model.HostConfig;

import io.awspring.cloud.autoconfigure.s3.S3ClientCustomizer;
import io.floci.testcontainers.FlociContainer;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;
import org.testcontainers.utility.DockerImageName;

import software.amazon.awssdk.services.s3.S3Client;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.container.ContainerConfigurer;
import io.arconia.dev.services.core.registration.DevServiceCategories;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.floci.aws.FlociAwsDevServicesAutoConfiguration.FlociAwsDevServicesRegistrar;
import io.arconia.dev.services.floci.aws.FlociAwsDevServicesAutoConfiguration.S3Configuration;

/**
 * Auto-configuration for Floci AWS Dev Services.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("floci-aws")
@EnableConfigurationProperties(FlociAwsDevServicesProperties.class)
@Import({FlociAwsDevServicesRegistrar.class, S3Configuration.class})
public final class FlociAwsDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "floci-aws";

    static final String COMPATIBLE_IMAGE_NAME = "floci/floci";

    static final String UI_PATH = "/_floci/ui";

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
        List<String> initScriptPaths = properties.getInitScriptPaths();
        for (int i = 0; i < initScriptPaths.size(); i++) {
            String initScriptPath = initScriptPaths.get(i);
            container.withCopyFileToContainer(ContainerConfigurer.resolveMountableFile(initScriptPath, INIT_SCRIPT_FILE_MODE),
                    initScriptContainerPath(i, initScriptPath));
        }
        return container;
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
            var initScriptPaths = bindProperties(FlociAwsDevServicesProperties.CONFIG_PREFIX, FlociAwsDevServicesProperties.class)
                    .getInitScriptPaths();
            if (!initScriptPaths.isEmpty()) {
                validateInitScripts(initScriptPaths);
                // The init scripts need the AWS CLI or boto3, which only the compat image comes with.
                setDefaultProperty(FlociAwsDevServicesProperties.CONFIG_PREFIX + ".image-name",
                        new FlociAwsDevServicesProperties().getImageName() + COMPAT_TAG_SUFFIX);
            }

            var properties = bindProperties(FlociAwsDevServicesProperties.CONFIG_PREFIX, FlociAwsDevServicesProperties.class);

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

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(S3Client.class)
    static class S3Configuration {

        @Bean
        S3ClientCustomizer flociS3PathStyleCustomizer() {
            return builder -> builder.forcePathStyle(true);
        }

    }

}
