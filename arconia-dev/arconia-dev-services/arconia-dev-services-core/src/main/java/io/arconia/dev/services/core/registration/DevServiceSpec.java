package io.arconia.dev.services.core.registration;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.Assert;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;
import org.springframework.util.function.ThrowingConsumer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.containers.GenericContainer;

import io.arconia.dev.services.api.config.DevServicesProperties;
import io.arconia.dev.services.api.registration.HttpUrls;
import io.arconia.dev.services.core.registration.DevServiceDefinition.LinkDefinition;
import io.arconia.dev.services.core.registration.DevServiceDefinition.PortBinding;

/**
 * Specification of a single dev service.
 */
public final class DevServiceSpec {

    /**
     * The names a dev service can be given. The name becomes part of bean names, container
     * labels, and the default network alias of the container, so it is kept to the character
     * set valid in all of them.
     */
    private static final Pattern NAME_PATTERN = Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*+");

    @Nullable
    private String name;

    @Nullable
    private String title;

    @Nullable
    private String documentation;

    @Nullable
    private Class<?> registrarType;

    @Nullable
    private String icon;

    @Nullable
    private String description;

    @Nullable
    private String category;

    @Nullable
    private DevServicesProperties properties;

    @Nullable
    private Class<? extends GenericContainer<?>> containerType;

    @Nullable
    private Supplier<? extends GenericContainer<?>> containerSupplier;

    @Nullable
    private String serviceConnectionName;

    @Nullable
    private Integer port;

    private final List<PortBinding> additionalPorts = new ArrayList<>();

    private final List<LinkDefinition> links = new ArrayList<>();

    @Nullable
    private ThrowingConsumer<ContainerState> initializer;

    DevServiceSpec() {}

    /**
     * The logical name of the dev service.
     */
    public DevServiceSpec name(String name) {
        this.name = name;
        return this;
    }

    /**
     * The title of the dev service, which is the name of the product it runs, such as
     * {@code PostgreSQL}. It is how the dev service is presented to the developer.
     */
    public DevServiceSpec title(String title) {
        this.title = title;
        return this;
    }

    /**
     * What the dev service provides, in a sentence. It is optional, and worth setting when
     * there is more to say than the title.
     */
    public DevServiceSpec description(@Nullable String description) {
        this.description = description;
        return this;
    }

    /**
     * The URL of the documentation of the dev service, which developer tooling links to. The
     * dev services of Arconia link to their page in the documentation of Arconia by default.
     */
    public DevServiceSpec documentation(@Nullable String documentation) {
        this.documentation = documentation;
        return this;
    }

    /**
     * The class that registers the dev service, which tells whether it is one of the dev
     * services of Arconia.
     */
    DevServiceSpec registeredBy(@Nullable Class<?> registrarType) {
        this.registrarType = registrarType;
        return this;
    }

    /**
     * The documentation set for the dev service or, for a dev service of Arconia without one,
     * its page in the documentation of Arconia.
     */
    private @Nullable String resolveDocumentation(String name) {
        return (documentation != null) ? documentation : DevServiceConventions.documentation(registrarType, name);
    }

    /**
     * What the names of the configuration properties of the dev service start with: the prefix
     * their class is annotated with, which is how the properties of a dev service are declared.
     * Developer tooling uses it to show the properties of the dev service.
     */
    private static @Nullable String propertiesPrefix(DevServicesProperties properties) {
        return propertiesPrefix(ClassUtils.getUserClass(properties));
    }

    /**
     * The prefix the given properties class is annotated with, if any.
     */
    static @Nullable String propertiesPrefix(Class<?> type) {
        ConfigurationProperties annotation = AnnotatedElementUtils.findMergedAnnotation(type, ConfigurationProperties.class);
        return (annotation != null && StringUtils.hasText(annotation.prefix())) ? annotation.prefix() : null;
    }

    /**
     * The name of the icon that developer tooling, such as the Arconia Dev UI, shows for the
     * dev service. It is the name of an icon of the <a href="https://lucide.dev/icons">Lucide</a>
     * icon set, such as {@code database}. A dev service without an icon is shown without one.
     */
    public DevServiceSpec icon(@Nullable String icon) {
        this.icon = icon;
        return this;
    }

    /**
     * The category of mutually exclusive dev services this dev service belongs to, if any.
     * Only one dev service per category can be active in an application: registering a second
     * one fails at startup. Use the {@link DevServiceCategories} constants to share a category
     * with the built-in dev services.
     */
    public DevServiceSpec category(@Nullable String category) {
        this.category = category;
        return this;
    }

    /**
     * The configuration properties of the dev service.
     */
    public DevServiceSpec properties(DevServicesProperties properties) {
        this.properties = properties;
        return this;
    }

    /**
     * The container to register for the dev service: its type and a supplier
     * function providing the instance.
     */
    public <C extends GenericContainer<?>> DevServiceSpec container(Class<C> type, Supplier<? extends C> supplier) {
        this.containerType = type;
        this.containerSupplier = supplier;
        return this;
    }

    /**
     * The name of the {@link ServiceConnection} annotation added to the registered container bean.
     * <p>
     * By default, the annotation is added with no explicit name, and Spring Boot determines
     * the connection details to provide from the container type. Set a name when they are
     * determined from the name of the service instead, which is the case when no
     * technology-specific container type is available or supported by Spring Boot.
     */
    public DevServiceSpec serviceConnectionName(String serviceConnectionName) {
        this.serviceConnectionName = serviceConnectionName;
        return this;
    }

    /**
     * The container port of the main service the dev service provides, which the common
     * {@code port} property binds to a fixed port on the host when set. The framework applies
     * the binding when it creates the container. A dev service declaring no port can't be
     * given a fixed one: setting the {@code port} property for it fails at startup.
     */
    public DevServiceSpec port(int containerPort) {
        this.port = containerPort;
        return this;
    }

    /**
     * Another container port the dev service binds to the given fixed port on the host, such as
     * the port of a management console configured through a property of the dev service. A host
     * port of 0, the default of such a property, binds nothing: the container port is published
     * on a random available port. The framework applies the binding when it creates the container.
     */
    public DevServiceSpec additionalPort(int containerPort, int hostPort) {
        additionalPorts.add(new PortBinding(containerPort, hostPort));
        return this;
    }

    /**
     * A link the dev service exposes, such as a management console or an administration API,
     * at the given container port. The link is resolved against the port mapping of the
     * container the dev service runs in, whether started by this application or discovered.
     */
    public DevServiceSpec link(String label, int port) {
        return link(label, port, "");
    }

    /**
     * A link the dev service exposes at the given container port and path. The path is
     * empty or starts with a slash.
     */
    public DevServiceSpec link(String label, int port, String path) {
        links.add(new LinkDefinition(label, port, path));
        return this;
    }

    /**
     * Brings the container of the dev service to the state the application needs, such as
     * creating the virtual hosts of a message broker or pulling the models of an inference server.
     * <p>
     * The framework runs the initializer when the application discovers a container of the dev
     * service started by another application, before the application connects to it. For the
     * container the application starts, the container must run the same initializer itself from
     * {@code containerIsStarted}, the only point reached before the application connects to it.
     * <p>
     * The application runs the initializer once on each container it uses: after a restart of
     * Spring Boot DevTools, a container it has already initialized is left as it is. Still, the
     * initializer may run several times on the same container, also at once: from each application
     * sharing it, and whenever a container is reused. So it must be idempotent and only add what
     * is missing, never change or remove what exists, since another application may rely on it.
     * A failure fails the startup of the application.
     */
    public DevServiceSpec initializer(ThrowingConsumer<ContainerState> initializer) {
        this.initializer = initializer;
        return this;
    }

    /**
     * Check that the specification is complete and consistent, and build the definition of the
     * dev service from it. Every failure names the dev service, once its name is known.
     */
    DevServiceDefinition build() {
        Assert.hasText(name, "Dev Service name cannot be null or empty");
        Assert.isTrue(NAME_PATTERN.matcher(name).matches(),
                () -> "Dev Service name must contain only lowercase letters, digits, and single dashes between them: " + name);
        String prefix = "Dev Service '%s': ".formatted(name);

        Assert.hasText(title, () -> prefix + "title cannot be null or empty");
        Assert.isTrue(description == null || StringUtils.hasText(description), () -> prefix + "description cannot be empty");
        Assert.isTrue(icon == null || NAME_PATTERN.matcher(icon).matches(),
                () -> prefix + "icon must contain only lowercase letters, digits, and single dashes between them: " + icon);
        Assert.isTrue(documentation == null || HttpUrls.isHttpUrl(documentation),
                () -> prefix + "documentation must be an HTTP or HTTPS URL: " + documentation);
        Assert.isTrue(category == null || StringUtils.hasText(category), () -> prefix + "category cannot be empty");
        Assert.notNull(properties, () -> prefix + "properties cannot be null");
        Assert.notNull(containerType, () -> prefix + "container type cannot be null");
        Assert.notNull(containerSupplier, () -> prefix + "container supplier cannot be null");
        Assert.isTrue(serviceConnectionName == null || StringUtils.hasText(serviceConnectionName),
                () -> prefix + "service connection name cannot be empty");

        // What the dev service declares is checked in any case: a mistake there is a bug of the dev service.
        validateDeclaredPorts(prefix);
        links.forEach(link -> validateLink(prefix, link));

        // What the user configures is checked only for an enabled dev service, so that disabling a
        // dev service always works, also to get past a configuration it would reject.
        if (properties.isEnabled()) {
            validateProperties(prefix, properties);
            validateConfiguredPorts(prefix, properties);
        }

        return DevServiceDefinition.builder()
                .name(name)
                .title(title)
                .description(description)
                .documentation(resolveDocumentation(name))
                .propertiesPrefix(propertiesPrefix(properties))
                .icon(icon)
                .category(category)
                .properties(properties)
                .container(containerType, containerSupplier)
                .serviceConnectionName(serviceConnectionName)
                .port(port)
                .additionalPorts(additionalPorts)
                .links(links)
                .initializer(initializer)
                .build();
    }

    /**
     * Check the container ports the dev service declares, each of them once.
     */
    private void validateDeclaredPorts(String prefix) {
        Set<Integer> containerPorts = new HashSet<>();
        if (port != null) {
            requirePort(prefix, port, "container port");
            containerPorts.add(port);
        }
        for (PortBinding additionalPort : additionalPorts) {
            requirePort(prefix, additionalPort.containerPort(), "additional container port");
            Assert.isTrue(containerPorts.add(additionalPort.containerPort()),
                    () -> prefix + "container port " + additionalPort.containerPort() + " is declared more than once");
        }
    }

    /**
     * Check the fixed host ports the declared container ports are bound to, and that a fixed port
     * configured through the {@code port} property has a container port to bind to, so that the
     * property is never silently ignored.
     */
    private void validateConfiguredPorts(String prefix, DevServicesProperties properties) {
        int fixedPort = properties.getPort();
        Assert.isTrue(fixedPort >= 0 && fixedPort <= 65535,
                () -> prefix + "the 'port' property must be between 0 and 65535, but was: " + fixedPort);
        Assert.state(port != null || fixedPort == 0,
                () -> prefix + "the 'port' property is set to " + fixedPort + ", but the dev service declares no container port to bind it to");
        for (PortBinding additionalPort : additionalPorts) {
            Assert.isTrue(additionalPort.hostPort() >= 0 && additionalPort.hostPort() <= 65535,
                    () -> prefix + "the host port for container port " + additionalPort.containerPort() + " must be between 0 and 65535, but was: " + additionalPort.hostPort());
        }
    }

    /**
     * Check the values the common properties contract requires, so that an implementation
     * returning null, as a hand-written properties class may, is reported by property name
     * rather than failing deep inside the framework or Testcontainers.
     */
    private static void validateProperties(String prefix, DevServicesProperties properties) {
        Assert.hasText(properties.getImageName(), () -> prefix + "the 'image-name' property cannot be null or empty");
        Assert.notNull(properties.getEnvironment(), () -> prefix + "the 'environment' property cannot be null");
        Assert.notNull(properties.getNetworkAliases(), () -> prefix + "the 'network-aliases' property cannot be null");
        Assert.notNull(properties.getResources(), () -> prefix + "the 'resources' property cannot be null");
        Assert.notNull(properties.getReuseStrategy(), () -> prefix + "the 'reuse-strategy' property cannot be null");
        Assert.notNull(properties.getVolumes(), () -> prefix + "the 'volumes' property cannot be null");
        Duration startupTimeout = properties.getStartupTimeout();
        Assert.notNull(startupTimeout, () -> prefix + "the 'startup-timeout' property cannot be null");
        Assert.isTrue(startupTimeout.isPositive(), () -> prefix + "the 'startup-timeout' property must be positive, but was: " + startupTimeout);
    }

    private static void validateLink(String prefix, LinkDefinition link) {
        Assert.hasText(link.label(), () -> prefix + "link label cannot be null or empty");
        requirePort(prefix, link.port(), "link port");
        Assert.isTrue(link.path().isEmpty() || link.path().startsWith("/"),
                () -> prefix + "link path must be empty or start with '/': " + link.path());
    }

    private static void requirePort(String prefix, int port, String what) {
        Assert.isTrue(port > 0 && port <= 65535, () -> prefix + what + " must be between 1 and 65535, but was: " + port);
    }

}
