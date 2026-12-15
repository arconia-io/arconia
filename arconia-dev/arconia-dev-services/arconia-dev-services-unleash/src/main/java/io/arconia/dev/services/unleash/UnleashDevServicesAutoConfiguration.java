package io.arconia.dev.services.unleash;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;
import org.testcontainers.utility.DockerImageName;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.container.ContainerConfigurer;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.unleash.UnleashDevServicesAutoConfiguration.UnleashDevServicesRegistrar;
import io.arconia.testcontainers.unleash.UnleashContainer;

/**
 * Auto-configuration for Unleash Dev Services.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("unleash")
@EnableConfigurationProperties(UnleashDevServicesProperties.class)
@Import(UnleashDevServicesRegistrar.class)
public final class UnleashDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "unleash";

    static final String COMPATIBLE_IMAGE_NAME = "unleashorg/unleash-server";

    // The file is read by the user Unleash runs as, which is not the owner of a copied file.
    private static final int IMPORT_FILE_MODE = 0644;

    static UnleashContainer createContainer(UnleashDevServicesProperties properties) {
        UnleashContainer container = new UnleashContainer(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME))
                .withPostgresImage(properties.getPostgresImageName());
        String importPath = properties.getImportPath();
        if (StringUtils.hasText(importPath)) {
            container.withImportFile(ContainerConfigurer.resolveMountableFile(importPath, IMPORT_FILE_MODE));
        }
        return container;
    }

    static class UnleashDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(UnleashDevServicesProperties.CONFIG_PREFIX, UnleashDevServicesProperties.class);

            registry.registerDevService(service -> service
                    .name(SERVICE_NAME)
                    .title("Unleash")
                    .description("Feature flag management platform for defining feature flags and rolling them out.")
                    .icon("flag")
                    .properties(properties)
                    .container(UnleashContainer.class, () -> createContainer(properties))
                    .port(UnleashContainer.HTTP_PORT)
                    .link("Unleash UI", UnleashContainer.HTTP_PORT));
        }

    }

}
