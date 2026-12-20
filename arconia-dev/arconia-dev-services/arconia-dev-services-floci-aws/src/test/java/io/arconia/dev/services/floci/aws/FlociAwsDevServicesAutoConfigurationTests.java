package io.arconia.dev.services.floci.aws;

import java.net.URI;
import java.util.List;

import io.awspring.cloud.autoconfigure.core.AwsConnectionDetails;
import io.floci.testcontainers.FlociContainer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.testcontainers.containers.GenericContainer;

import io.arconia.dev.services.api.config.ReuseStrategy;
import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.core.container.DevServiceContainerCustomizer;
import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;
import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

/**
 * Tests for {@link FlociAwsDevServicesAutoConfiguration}.
 */
class FlociAwsDevServicesAutoConfigurationTests extends BaseDevServicesAutoConfigurationTests {

    FlociAwsDevServicesAutoConfigurationTests() {
        super(FlociAwsDevServicesAutoConfiguration.class, "floci-aws", FlociContainer.class, AwsConnectionDetails.class);
    }

    @Override
    protected GenericContainer<?> createDiscoverableContainer(String ownerId) {
        var properties = new FlociAwsDevServicesProperties();
        return asDiscoverableContainer(FlociAwsDevServicesAutoConfiguration.createContainer(properties), properties, ownerId);
    }

    @Override
    protected void assertDiscoveredConnectionDetails(AssertableApplicationContext context, GenericContainer<?> discoveredContainer) {
        FlociContainer flociContainer = (FlociContainer) discoveredContainer;
        AwsConnectionDetails connectionDetails = context.getBean(AwsConnectionDetails.class);
        assertThat(connectionDetails.getEndpoint()).isEqualTo(URI.create(flociContainer.getEndpoint()));
        assertThat(connectionDetails.getRegion()).isEqualTo(flociContainer.getRegion());
        assertThat(connectionDetails.getAccessKey()).isEqualTo(flociContainer.getAccessKey());
        assertThat(connectionDetails.getSecretKey()).isEqualTo(flociContainer.getSecretKey());
    }

    @Test
    @DisabledIfDockerUnavailable
    void selinuxLabelsDisabledWhenDockerSocketIsMounted() {
        contextRunnerWithContainerLifecycle().run(context -> {
            var hostConfig = context.getBean(FlociContainer.class).getContainerInfo().getHostConfig();
            assertThat(hostConfig.getBinds()).anyMatch(bind -> bind.getVolume().getPath().equals("/var/run/docker.sock"));
            assertThat(hostConfig.getSecurityOpts()).contains("label=disable");
        });
    }

    @Test
    @DisabledIfDockerUnavailable
    void selinuxLabelsNotDisabledWithoutDockerSocket() {
        contextRunnerWithContainerLifecycle()
                .withBean(DockerSocketCustomizer.class)
                .run(context -> {
                    var hostConfig = context.getBean(FlociContainer.class).getContainerInfo().getHostConfig();
                    assertThat(hostConfig.getSecurityOpts()).isNullOrEmpty();
                });
    }

    @Test
    @DisabledIfDockerUnavailable
    void devServiceLinksExposeFlociUi() {
        contextRunnerWithContainerLifecycle().run(context -> {
            var container = context.getBean(getContainerClass());
            List<DevServiceLink> links = context.getBean(DevServiceRegistration.class).getLinks();
            assertThat(links).extracting(DevServiceLink::label).containsExactly("Floci UI");
            assertThat(links).extracting(DevServiceLink::url).containsExactly(
                    "http://" + container.getHost() + ":" + container.getMappedPort(FlociContainer.PORT) + "/_floci/ui");
        });
    }

    @Test
    void uiPortAvailableByDefault() {
        getContextRunner().run(context -> {
            String uiPort = context.getBean(FlociContainer.class).getEnvMap().get("FLOCI_SERVICES_UI_PORT");
            assertThat(uiPort).isNotNull();
            assertThat(Integer.parseInt(uiPort)).isPositive().isNotEqualTo(4500);
        });
    }

    @Test
    void configuredUiPortKept() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.floci-aws.ui-port=4501")
                .run(context -> assertThat(context.getBean(FlociContainer.class).getEnvMap())
                        .containsEntry("FLOCI_SERVICES_UI_PORT", "4501"));
    }

    @Test
    void uiPortOutOfRangeFailsStartup() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.floci-aws.ui-port=65536")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure()
                        .hasMessageContaining("'ui-port'")
                        .hasMessageContaining("65536"));
    }

    @Test
    void uiPortOnlySetWhenConfiguredWithTestcontainersReuse() {
        var properties = new FlociAwsDevServicesProperties();
        properties.setReuseStrategy(ReuseStrategy.TESTCONTAINERS);
        assertThat(FlociAwsDevServicesAutoConfiguration.createContainer(properties).getEnvMap())
                .doesNotContainKey("FLOCI_SERVICES_UI_PORT");

        properties.setUiPort(4501);
        assertThat(FlociAwsDevServicesAutoConfiguration.createContainer(properties).getEnvMap())
                .containsEntry("FLOCI_SERVICES_UI_PORT", "4501");
    }

    @Test
    void compatImageByDefaultWithInitScripts() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.floci-aws.init-script-paths=classpath:floci/create-bucket.sh")
                .run(context -> assertThat(context.getEnvironment().getProperty("arconia.dev.services.floci-aws.image-name"))
                        .isEqualTo(new FlociAwsDevServicesProperties().getImageName() + "-compat"));
    }

    @Test
    void configuredImageKeptWithInitScripts() {
        getContextRunner()
                .withPropertyValues(
                        "arconia.dev.services.floci-aws.init-script-paths=classpath:floci/create-bucket.sh",
                        "arconia.dev.services.floci-aws.image-name=floci/floci:latest-compat")
                .run(context -> assertThat(context.getEnvironment().getProperty("arconia.dev.services.floci-aws.image-name"))
                        .isEqualTo("floci/floci:latest-compat"));
    }

    @Test
    void defaultImageKeptWithoutInitScripts() {
        getContextRunner()
                .run(context -> assertThat(context.getEnvironment().getProperty("arconia.dev.services.floci-aws.image-name"))
                        .isNull());
    }

    @Test
    void s3PathStyleAccessEnabledByDefault() {
        getContextRunner()
                .run(context -> assertThat(context.getEnvironment()
                        .getProperty(FlociAwsDevServicesAutoConfiguration.S3_PATH_STYLE_PROPERTY)).isEqualTo("true"));
    }

    @Test
    void configuredS3PathStyleAccessKept() {
        getContextRunner()
                .withPropertyValues(FlociAwsDevServicesAutoConfiguration.S3_PATH_STYLE_PROPERTY + "=false")
                .run(context -> assertThat(context.getEnvironment()
                        .getProperty(FlociAwsDevServicesAutoConfiguration.S3_PATH_STYLE_PROPERTY)).isEqualTo("false"));
    }

    @Test
    void initScriptWithUnsupportedTypeFailsStartup() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.floci-aws.init-script-paths=classpath:floci/create-bucket.txt")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure()
                        .hasMessageContaining("classpath:floci/create-bucket.txt")
                        .hasMessageContaining("neither a shell script (.sh) nor a Python script (.py)"));
    }

    @Test
    void validateInitScriptsAcceptsShellAndPythonScripts() {
        FlociAwsDevServicesAutoConfiguration.validateInitScripts(List.of("classpath:init.sh", "file:/tmp/init.py"));
    }

    @Test
    void validateInitScriptsRejectsOtherTypes() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> FlociAwsDevServicesAutoConfiguration.validateInitScripts(List.of("classpath:init.sh", "init.json")))
                .withMessageContaining("'init.json'");
    }

    @Test
    void initScriptsKeepTheirOrderInTheContainer() {
        assertThat(FlociAwsDevServicesAutoConfiguration.initScriptContainerPath(0, "classpath:floci/tables.sh"))
                .isEqualTo("/etc/floci/init/ready.d/01-tables.sh");
        assertThat(FlociAwsDevServicesAutoConfiguration.initScriptContainerPath(1, "file:/home/me/buckets.py"))
                .isEqualTo("/etc/floci/init/ready.d/02-buckets.py");
    }

    static class DockerSocketCustomizer implements DevServiceContainerCustomizer<FlociContainer> {

        @Override
        public void customize(FlociContainer container) {
            container.withDockerSocket(false);
        }

    }

}
