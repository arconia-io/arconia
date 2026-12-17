package io.arconia.dev.services.core.container;

import java.time.Duration;

import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.util.Assert;
import org.springframework.util.ClassUtils;
import org.testcontainers.containers.BindMode;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.utility.MountableFile;

import io.arconia.core.annotations.Internal;
import io.arconia.dev.services.api.config.DevServicesProperties;
import io.arconia.dev.services.api.config.JdbcDevServicesProperties;
import io.arconia.dev.services.api.config.ResourceMapping;
import io.arconia.dev.services.api.config.VolumeMapping;

/**
 * Applies the common dev service properties to a container and resolves the resources they refer to.
 */
@Internal
public final class ContainerConfigurer {

    private static final String RESOURCE_PREFIX_CLASSPATH = "classpath:";

    private static final String RESOURCE_PREFIX_FILE = "file:";

    private static final String JDBC_DATABASE_CONTAINER_CLASS = "org.testcontainers.containers.JdbcDatabaseContainer";

    private ContainerConfigurer() {}

    /**
     * Apply the common dev service properties to the given container.
     * <p>
     * A {@link JdbcDatabaseContainer} configured with {@link JdbcDevServicesProperties}
     * also gets its common properties applied.
     */
    public static void apply(GenericContainer<?> container, DevServicesProperties properties) {
        Assert.notNull(container, "container cannot be null");
        Assert.notNull(properties, "properties cannot be null");

        container
                .withEnv(properties.getEnvironment())
                .withNetworkAliases(properties.getNetworkAliases().toArray(new String[]{}))
                .withStartupTimeout(properties.getStartupTimeout());
        for (ResourceMapping resource : properties.getResources()) {
            container.withCopyFileToContainer(resolveMountableFile(resource.sourcePath()), resource.containerPath());
        }
        volumes(container, properties);

        if (properties instanceof JdbcDevServicesProperties jdbcProperties
                && ClassUtils.isPresent(JDBC_DATABASE_CONTAINER_CLASS, ContainerConfigurer.class.getClassLoader())) {
            jdbc(container, jdbcProperties);
        }
    }

    private static void volumes(GenericContainer<?> container, DevServicesProperties properties) {
        for (VolumeMapping volume : properties.getVolumes()) {
            container.withFileSystemBind(volume.hostPath(), volume.containerPath(), BindMode.READ_WRITE);
        }
    }

    private static void jdbc(GenericContainer<?> container, JdbcDevServicesProperties properties) {
        if (!(container instanceof JdbcDatabaseContainer<?> jdbcContainer)) {
            return;
        }
        jdbcContainer
                .withUsername(properties.getUsername())
                .withPassword(properties.getPassword())
                .withDatabaseName(properties.getDbName())
                .withInitScripts(properties.getInitScriptPaths().stream().map(ContainerConfigurer::resolveInitScript).toList())
                // The startup timeout is applied again for a JDBC container that keeps the default of
                // JdbcDatabaseContainer, which polls the database with a test query instead of using the
                // wait strategy, bounded by its own startupTimeoutSeconds (120 seconds by default).
                // The containers of the built-in dev services wait with the wait strategy instead.
                .withStartupTimeoutSeconds(wholeSeconds(properties.getStartupTimeout()));
    }

    /**
     * Resolve the path of a database init script into the classpath location Testcontainers loads
     * it from, with or without the {@code classpath:} prefix. A script that is not there fails
     * here, before the container starts, instead of once the database is ready. Testcontainers
     * loads init scripts from the classpath only, so a host filesystem path is refused.
     */
    private static String resolveInitScript(String initScriptPath) {
        Assert.hasText(initScriptPath, "initScriptPath cannot be null or empty");
        if (initScriptPath.startsWith(RESOURCE_PREFIX_FILE)) {
            throw new IllegalArgumentException("Init script not supported: %s. The 'init-script-paths' property takes classpath locations only."
                    .formatted(initScriptPath));
        }
        String path = initScriptPath.startsWith(RESOURCE_PREFIX_CLASSPATH)
                ? initScriptPath.substring(RESOURCE_PREFIX_CLASSPATH.length()) : initScriptPath;
        ClassPathResource initScript = new ClassPathResource(path);
        if (!initScript.exists()) {
            throw new IllegalArgumentException("Init script not found in classpath: %s. Check the 'init-script-paths' property."
                    .formatted(initScriptPath));
        }
        return initScript.getPath();
    }

    /**
     * The given timeout in whole seconds, rounded up so that a sub-second timeout still gives the
     * database one poll instead of none.
     */
    private static int wholeSeconds(Duration timeout) {
        return (int) Math.max(1, Math.ceil(timeout.toMillis() / 1000.0));
    }

    /**
     * Resolve a source path into a mountable file with the permissions of the source, applying
     * the same rules as {@link #resolveMountableFile(String, int)}.
     *
     * @throws IllegalArgumentException if the resource exists in neither location.
     */
    static MountableFile resolveMountableFile(String sourcePath) {
        return resolveLocation(sourcePath).toMountableFile(null);
    }

    /**
     * Resolve a source path from the classpath or the host filesystem into a mountable file
     * with the given POSIX file mode, applying the same rules as the {@code resources} property:
     * an explicit {@code classpath:} or {@code file:} prefix selects the location, otherwise the
     * classpath is tried first and the host filesystem second.
     * <p>
     * A mode is needed whenever the container process reads the copied file as a non-root user:
     * a resource extracted from a jar does not carry usable permissions of its own.
     *
     * @throws IllegalArgumentException if the resource exists in neither location.
     */
    public static MountableFile resolveMountableFile(String sourcePath, int mode) {
        return resolveLocation(sourcePath).toMountableFile(mode);
    }

    /**
     * Resolve a source path into a {@link Resource}, applying the same rules as
     * {@link #resolveMountableFile(String, int)}, so that a dev service can read a mapped resource
     * (for example, to derive configuration from it) using the very lookup that will later copy
     * it into the container.
     *
     * @throws IllegalArgumentException if the resource exists in neither location.
     */
    public static Resource resolveResource(String sourcePath) {
        return resolveLocation(sourcePath).toResource();
    }

    /**
     * Where a source path resolves to, with the prefix (if any) stripped.
     */
    private record ResourceLocation(boolean classpath, String path) {

        Resource toResource() {
            return classpath ? new ClassPathResource(path) : new FileSystemResource(path);
        }

        /**
         * The resource as a mountable file, with the given POSIX file mode or, when null, the
         * permissions of the source.
         */
        MountableFile toMountableFile(@Nullable Integer mode) {
            return classpath ? MountableFile.forClasspathResource(path, mode) : MountableFile.forHostPath(path, mode);
        }

    }

    private static ResourceLocation resolveLocation(String resourcePath) {
        Assert.hasText(resourcePath, "resourcePath cannot be null or empty");

        // 1. Handle explicit prefixes.
        if (resourcePath.startsWith(RESOURCE_PREFIX_CLASSPATH)) {
            String path = resourcePath.substring(RESOURCE_PREFIX_CLASSPATH.length());
            return requireExisting(new ResourceLocation(true, path), resourcePath);
        }

        if (resourcePath.startsWith(RESOURCE_PREFIX_FILE)) {
            String path = resourcePath.substring(RESOURCE_PREFIX_FILE.length());
            return requireExisting(new ResourceLocation(false, path), resourcePath);
        }

        // 2. When no prefixes, try classpath first.
        if (new ClassPathResource(resourcePath).exists()) {
            return new ResourceLocation(true, resourcePath);
        }

        // 3. If not found, try filesystem.
        if (new FileSystemResource(resourcePath).exists()) {
            return new ResourceLocation(false, resourcePath);
        }

        // 4. If still not found, throw an exception.
        throw new IllegalArgumentException("Resource not found in classpath or filesystem: " + resourcePath);
    }

    /**
     * Validate a prefixed path, so that a missing resource is reported the same way whether or
     * not the location was stated explicitly, and names the path as the user wrote it.
     */
    private static ResourceLocation requireExisting(ResourceLocation location, String resourcePath) {
        if (!location.toResource().exists()) {
            throw new IllegalArgumentException("Resource not found in %s: %s"
                    .formatted(location.classpath() ? "classpath" : "filesystem", resourcePath));
        }
        return location;
    }


}
