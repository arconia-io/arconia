package io.arconia.dev.services.ollama;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.testcontainers.beans.TestcontainerBeanDefinition;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.ollama.OllamaContainer;
import org.testcontainers.utility.DockerImageName;

import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;
import io.arconia.dev.services.tests.DevServiceContainers;
import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link OllamaDevServicesAutoConfiguration}.
 */
@DisabledIfDockerUnavailable
class OllamaDevServicesAutoConfigurationTests extends BaseDevServicesAutoConfigurationTests {

    /**
     * Two variants of a very small embedding model, keeping the pulls cheap
     * while still exercising more than one model.
     */
    private static final String TEST_MODEL = "all-minilm:22m";

    private static final String OTHER_TEST_MODEL = "all-minilm:33m";

    OllamaDevServicesAutoConfigurationTests() {
        super(OllamaDevServicesAutoConfiguration.class, "ollama", OllamaContainer.class, OllamaConnectionDetails.class);
    }

    @Override
    protected ApplicationContextRunner getContextRunner() {
        return super.getContextRunner().withPropertyValues("arconia.dev.services.ollama.ignore-native-service=true");
    }

    @Override
    protected GenericContainer<?> createDiscoverableContainer(String ownerId) {
        var properties = new OllamaDevServicesProperties();
        return asDiscoverableContainer(OllamaDevServicesAutoConfiguration.createContainer(properties), properties, ownerId);
    }

    @Override
    protected void assertDiscoveredConnectionDetails(AssertableApplicationContext context, GenericContainer<?> discoveredContainer) {
        OllamaConnectionDetails connectionDetails = context.getBean(OllamaConnectionDetails.class);
        assertThat(connectionDetails.getBaseUrl()).isEqualTo(((OllamaContainer) discoveredContainer).getEndpoint());
    }

    @Test
    void withoutTheSpringAiOllamaModuleThenContainerIsStillRegistered() {
        getContextRunner()
                .withClassLoader(new FilteredClassLoader(OllamaConnectionDetails.class))
                .withSystemProperties("arconia.bootstrap.mode=dev")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    String[] containerBeanNames = context.getBeanNamesForType(getContainerClass());
                    assertThat(containerBeanNames).hasSize(1);
                    var beanDefinition = (TestcontainerBeanDefinition) context.getBeanFactory().getBeanDefinition(containerBeanNames[0]);
                    // The service connection is always declared: the connection details are provided
                    // for the libraries the application has, which may be none.
                    assertThat(beanDefinition.getAnnotations().isPresent(ServiceConnection.class)).isTrue();
                    // Whether another application can connect to the container depends on the libraries
                    // that application has.
                    assertThat(context.getBean(getContainerClass()).getLabels()).containsEntry(DevServiceLabels.DISCOVERABLE, "true");
                });
    }

    @Test
    void modelsPulledWhenConfigured() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.ollama.models=%s,%s".formatted(TEST_MODEL, OTHER_TEST_MODEL))
                .run(context -> {
                    var container = context.getBean(getContainerClass());
                    container.start();
                    try {
                        var result = container.execInContainer("ollama", "list");
                        assertThat(result.getExitCode()).isZero();
                        assertThat(result.getStdout()).contains(TEST_MODEL, OTHER_TEST_MODEL);
                    }
                    finally {
                        container.stop();
                    }
                });
    }

    @Test
    void modelsPulledIntoDiscoveredContainer() throws Exception {
        DevServiceContainers.awaitNoDiscoverableContainer(getServiceName());
        try (var discoveredContainer = createDiscoverableContainer("another-application")) {
            discoveredContainer.start();

            getContextRunner()
                    .withSystemProperties("arconia.bootstrap.mode=dev")
                    .withPropertyValues("arconia.dev.services.ollama.reuse-strategy=framework",
                            "arconia.dev.services.ollama.models=" + TEST_MODEL)
                    .run(context -> {
                        assertThat(context).doesNotHaveBean(getContainerClass());
                        var result = discoveredContainer.execInContainer("ollama", "list");
                        assertThat(result.getExitCode()).isZero();
                        assertThat(result.getStdout()).contains(TEST_MODEL);
                    });
        }
    }

    @Test
    void springAiPullsMissingModelsByDefault() {
        getContextRunner().run(context -> assertThat(context.getEnvironment()
                .getProperty(OllamaDevServicesAutoConfiguration.PULL_MODEL_STRATEGY_PROPERTY)).isEqualTo("when_missing"));
    }

    @Test
    void springAiPullStrategyConfiguredByTheApplicationIsKept() {
        getContextRunner()
                .withPropertyValues(OllamaDevServicesAutoConfiguration.PULL_MODEL_STRATEGY_PROPERTY + "=never")
                .run(context -> assertThat(context.getEnvironment()
                        .getProperty(OllamaDevServicesAutoConfiguration.PULL_MODEL_STRATEGY_PROPERTY)).isEqualTo("never"));
    }

    @Test
    void nativeServiceUsedInsteadOfContainer() throws Exception {
        try (var ollama = FakeOllamaService.start()) {
            getContextRunner()
                    .withPropertyValues("arconia.dev.services.ollama.ignore-native-service=false",
                            "spring.ai.ollama.base-url=" + ollama.baseUrl(),
                            "arconia.dev.services.ollama.models=" + TEST_MODEL)
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context).doesNotHaveBean(getContainerClass());
                        assertThat(context.getEnvironment().getProperty(OllamaDevServicesAutoConfiguration.PULL_MODEL_STRATEGY_PROPERTY))
                                .isEqualTo("when_missing");
                    });
        }
    }

    @Test
    void modelsPulledIntoNativeService() {
        // An Ollama container the application reaches only through its base URL, as it would a native service.
        try (var nativeOllama = new OllamaContainer(DockerImageName.parse(new OllamaDevServicesProperties().getImageName())
                .asCompatibleSubstituteFor(ArconiaOllamaContainer.COMPATIBLE_IMAGE_NAME))) {
            nativeOllama.start();

            getContextRunner()
                    .withPropertyValues("arconia.dev.services.ollama.ignore-native-service=false",
                            "spring.ai.ollama.base-url=" + nativeOllama.getEndpoint(),
                            "arconia.dev.services.ollama.models=" + TEST_MODEL)
                    .run(context -> {
                        assertThat(context).doesNotHaveBean(getContainerClass());
                        var result = nativeOllama.execInContainer("ollama", "list");
                        assertThat(result.getExitCode()).isZero();
                        assertThat(result.getStdout()).contains(TEST_MODEL);
                    });
        }
    }

    @Test
    void modelsAlreadyAvailableNotPulledAgain() {
        var properties = new OllamaDevServicesProperties();
        properties.setModels(List.of(TEST_MODEL));
        try (var container = OllamaDevServicesAutoConfiguration.createContainer(properties)) {
            container.start();
            // A pull can't complete within this timeout, so the model must be skipped.
            properties.setPullTimeout(Duration.ofMillis(1));
            assertThatNoException().isThrownBy(() -> OllamaModels.pullMissing(container, properties));
        }
    }

    @Test
    void pullTimeoutExceededThenStartupFails() {
        getContextRunner()
                .withPropertyValues("arconia.dev.services.ollama.models=" + TEST_MODEL,
                        "arconia.dev.services.ollama.pull-timeout=1ms")
                .run(context -> {
                    var container = context.getBean(getContainerClass());
                    try {
                        assertThatThrownBy(container::start)
                                .hasStackTraceContaining("Pulling Ollama model '%s' didn't complete within PT0.001S".formatted(TEST_MODEL))
                                .hasStackTraceContaining("arconia.dev.services.ollama.pull-timeout");
                    }
                    finally {
                        container.stop();
                    }
                });
    }

    @Test
    void noModelPulledWhenNotConfigured() {
        getContextRunner()
                .run(context -> {
                    var container = context.getBean(getContainerClass());
                    container.start();
                    try {
                        var result = container.execInContainer("ollama", "list");
                        assertThat(result.getExitCode()).isZero();
                        assertThat(result.getStdout()).doesNotContain("all-minilm");
                    }
                    finally {
                        container.stop();
                    }
                });
    }

}
