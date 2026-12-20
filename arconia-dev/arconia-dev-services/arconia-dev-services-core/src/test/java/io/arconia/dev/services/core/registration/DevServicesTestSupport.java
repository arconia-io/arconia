package io.arconia.dev.services.core.registration;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.boot.autoconfigure.service.connection.ConnectionDetails;
import org.springframework.boot.autoconfigure.service.connection.ConnectionDetailsFactory;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.DefaultResourceLoader;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;

import io.arconia.core.bootstrap.BootstrapMode;
import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.core.TestDevServicesProperties;

/**
 * Fixtures shared by the dev service registration tests: registries wired for a given
 * scenario, dev service registrations, discovered containers, and the container types
 * used in place of real ones, none of which needs a container runtime.
 */
final class DevServicesTestSupport {

    private DevServicesTestSupport() {}

    // BOOTSTRAP MODE

    static void enableDevMode() {
        setBootstrapMode("dev");
    }

    static void enableTestMode() {
        setBootstrapMode("test");
    }

    static void resetBootstrapMode() {
        System.clearProperty(BootstrapMode.SYSTEM_PROPERTY);
    }

    private static void setBootstrapMode(String mode) {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, mode);
    }

    // REGISTRIES

    /**
     * A registry whose discovery returns the given container, or nothing, instead of querying
     * the container runtime.
     */
    static DevServicesRegistry registryDiscovering(DefaultListableBeanFactory beanFactory, @Nullable DiscoveredContainer result) {
        return new DevServicesRegistry(beanFactory, new StandardEnvironment(), new DefaultResourceLoader(),
                serviceName -> (result != null) ? List.of(result) : List.of(), () -> false);
    }

    /**
     * A registry whose Testcontainers reuse support check returns the given value instead of
     * reading the local Testcontainers configuration.
     */
    static DevServicesRegistry registryWithReuseSupport(DefaultListableBeanFactory beanFactory, boolean supported) {
        return new DevServicesRegistry(beanFactory, new StandardEnvironment(), new DefaultResourceLoader(), serviceName -> List.of(), () -> supported);
    }

    /**
     * A registry whose environment enables the shared network
     * ({@code arconia.dev.services.network.enabled=true}).
     */
    static DevServicesRegistry registryWithNetworkEnabled(DefaultListableBeanFactory beanFactory) {
        return new DevServicesRegistry(beanFactory, networkEnabledEnvironment(), new DefaultResourceLoader());
    }

    static StandardEnvironment networkEnabledEnvironment() {
        var environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("test-network",
                Map.of("arconia.dev.services.network.enabled", "true")));
        return environment;
    }

    /**
     * Register the given network as a proper bean definition, matching how the auto-configuration
     * exposes it, so it is resolved by {@code getBeanProvider(Network.class).getIfAvailable(...)}.
     */
    static void registerNetworkBean(DefaultListableBeanFactory beanFactory, Network network) {
        var beanDefinition = new RootBeanDefinition();
        beanDefinition.setBeanClass(network.getClass());
        beanDefinition.setInstanceSupplier(() -> network);
        beanFactory.registerBeanDefinition("devServicesNetwork", beanDefinition);
    }

    // REGISTRATIONS

    /**
     * Register a dev service with the default properties and no discovery.
     */
    static void registerPostgresDevService(DevServicesRegistry registry) {
        registry.registerDevService(service -> service
                .name("postgres")
                .title("Test Dev Service")
                .properties(TestDevServicesProperties.DEFAULT)
                .container(TestPostgresContainer.class, TestPostgresContainer::new));
    }

    /**
     * Register the {@code postgres} dev service with the {@code framework} reuse strategy. The
     * {@link PostgresConnectionDetailsFactory} connects to a discovered container of it.
     */
    static void registerSharedDevService(DevServicesRegistry registry) {
        registerSharedDevService(registry, service -> {});
    }

    static void registerSharedDevService(DevServicesRegistry registry, Consumer<DevServiceSpec> customizer) {
        registry.registerDevService(service -> {
            service.name("postgres")
                    .title("PostgreSQL Dev Service")
                    .properties(TestDevServicesProperties.FRAMEWORK)
                    .container(TestPostgresContainer.class, TestPostgresContainer::new);
            customizer.accept(service);
        });
    }

    /**
     * Register a dev service with the {@code framework} reuse strategy and no discovery in its
     * specification, as one that relies on its connection details factories.
     */
    static void registerFactoryDevService(DevServicesRegistry registry, String name) {
        registry.registerDevService(service -> service
                .name(name)
                .title("Test Dev Service")
                .properties(TestDevServicesProperties.FRAMEWORK)
                .container(TestPostgresContainer.class, TestPostgresContainer::new));
    }

    // DISCOVERED CONTAINERS

    /**
     * A running {@code postgres} container started by another application, publishing port 5432 on 54321.
     */
    static DiscoveredContainer discoveredContainer() {
        return discoveredContainer(Map.of());
    }

    /**
     * A running container of the dev service with the given name, started by another application.
     */
    static DiscoveredContainer discoveredContainer(String serviceName) {
        return discoveredContainer(Map.of(DevServiceLabels.NAME, serviceName));
    }

    /**
     * A running {@code postgres} container started by another application and created at the given time.
     */
    static DiscoveredContainer discoveredContainer(Instant createdAt) {
        DiscoveredContainer container = discoveredContainer();
        return DiscoveredContainer.builder()
                .containerInfo(container.getContainerInfo())
                .host(container.getHost())
                .createdAt(createdAt)
                .build();
    }

    static DiscoveredContainer discoveredContainer(Map<String, String> additionalLabels) {
        return discoveredContainer("abc123", additionalLabels);
    }

    /**
     * A running {@code postgres} container with the given ID, started by another application.
     */
    static DiscoveredContainer discoveredContainerWithId(String id) {
        return discoveredContainer(id, Map.of());
    }

    private static DiscoveredContainer discoveredContainer(String id, Map<String, String> additionalLabels) {
        Map<String, String> labels = new HashMap<>(Map.of(DevServiceLabels.NAME, "postgres", DevServiceLabels.DISCOVERABLE, "true"));
        labels.putAll(additionalLabels);
        return DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id(id)
                .imageName("postgres:latest")
                .names(List.of("shared-postgres"))
                .ports(List.of(new ContainerInfo.ContainerPort("0.0.0.0", 5432, 54321, "tcp")))
                .labels(labels)
                .state("running")
                .status("running")
                .build()).host("localhost").build();
    }

    // TYPES

    record TestConnectionDetails(String host) implements ConnectionDetails {}

    @FunctionalInterface
    interface OtherConnectionDetails extends ConnectionDetails {
        void connect();
    }

    // CONNECTION DETAILS FACTORIES, registered in META-INF/spring.factories

    record SharedConnectionDetails(String address) implements ConnectionDetails {}

    record SecondConnectionDetails(String image) implements ConnectionDetails {}

    record AdaptedConnectionDetails(String address) implements ConnectionDetails {}

    /**
     * Provides the connection details of the {@code postgres} dev service: the address of its
     * port 5432, so that a container not publishing it can't be connected to. The last container
     * it was asked for is recorded.
     */
    static class PostgresConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<TestConnectionDetails> {

        static final AtomicReference<@Nullable DiscoveredContainer> lastContainer = new AtomicReference<>();

        PostgresConnectionDetailsFactory() {
            super("postgres");
        }

        @Override
        protected TestConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            lastContainer.set(container);
            return new TestConnectionDetails(container.getHost() + ":" + container.getMappedPort(5432));
        }

    }

    /**
     * Provides the connection details of the {@code shared} dev service for a first library.
     */
    static class SharedConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<SharedConnectionDetails> {

        SharedConnectionDetailsFactory() {
            super("shared");
        }

        @Override
        protected SharedConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            return new SharedConnectionDetails(container.getHost() + ":" + container.getMappedPort(5432));
        }

    }

    /**
     * Provides the connection details of the {@code shared} dev service for a second library,
     * from the properties of the dev service.
     */
    static class SecondConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<SecondConnectionDetails> {

        SecondConnectionDetailsFactory() {
            super("shared");
        }

        @Override
        protected SecondConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            return new SecondConnectionDetails(container.getProperties(TestDevServicesProperties.class).getImageName());
        }

    }

    /**
     * Derives connection details from the ones of the first library, as Spring Boot derives the
     * ones of a database migration tool from the JDBC ones.
     */
    static class AdaptedConnectionDetailsFactory implements ConnectionDetailsFactory<SharedConnectionDetails, AdaptedConnectionDetails> {

        @Override
        public AdaptedConnectionDetails getConnectionDetails(SharedConnectionDetails source) {
            return new AdaptedConnectionDetails("adapted:" + source.address());
        }

    }

    /**
     * Fails to provide the connection details of the {@code failing} dev service.
     */
    /**
     * A library whose connection details type has the same simple name as the one of {@link SecondLibrary}.
     */
    static final class FirstLibrary {

        record ClashingConnectionDetails(String library) implements ConnectionDetails {}

        static class Factory extends DiscoveredContainerConnectionDetailsFactory<ClashingConnectionDetails> {

            Factory() {
                super("clashing");
            }

            @Override
            protected ClashingConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
                return new ClashingConnectionDetails("first");
            }

        }

    }

    /**
     * A library whose connection details type has the same simple name as the one of {@link FirstLibrary}.
     */
    static final class SecondLibrary {

        record ClashingConnectionDetails(String library) implements ConnectionDetails {}

        static class Factory extends DiscoveredContainerConnectionDetailsFactory<ClashingConnectionDetails> {

            Factory() {
                super("clashing");
            }

            @Override
            protected ClashingConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
                return new ClashingConnectionDetails("second");
            }

        }

    }

    static class FailingConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<SharedConnectionDetails> {

        FailingConnectionDetailsFactory() {
            super("failing");
        }

        @Override
        protected SharedConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
            throw new IllegalStateException("boom");
        }

    }

    record TestNetwork(String id) implements Network {
        @Override
        public String getId() {
            return id;
        }

        @Override
        public void close() {
        }
    }

    static class TestPostgresContainer extends GenericContainer<TestPostgresContainer> {
        TestPostgresContainer() {
            super("postgres:latest");
        }
    }

    /**
     * A container recording whether it was stopped and reporting whether it is running,
     * as a container kept across DevTools restarts, without requiring a container runtime.
     */
    static class RestartingContainer extends GenericContainer<RestartingContainer> {

        boolean stopped;

        boolean running = true;

        RestartingContainer() {
            super("postgres:latest");
        }

        @Override
        public void stop() {
            stopped = true;
        }

        @Override
        public boolean isRunning() {
            return running;
        }

    }

    /**
     * A container exposing port 8080 only, with the host and port mapping a started container
     * would report, so that link resolution can be exercised without Docker.
     */
    static class TestLinkContainer extends GenericContainer<TestLinkContainer> {
        TestLinkContainer() {
            super("postgres:latest");
        }

        @Override
        public String getHost() {
            return "localhost";
        }

        @Override
        public Integer getMappedPort(int originalPort) {
            if (originalPort != 8080) {
                throw new IllegalArgumentException("Requested port (" + originalPort + ") is not mapped");
            }
            return 1234;
        }

        @Override
        public String getContainerId() {
            return "test-link-container";
        }
    }

    /**
     * A {@link TestLinkContainer} that was never started, so it has no container identifier.
     */
    static class TestUnstartedLinkContainer extends TestLinkContainer {

        @Override
        public String getContainerId() {
            return null;
        }
    }

}
