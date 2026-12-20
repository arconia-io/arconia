package io.arconia.dev.services.lldap;

import java.util.Map;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.util.function.ThrowingConsumer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.ldap.LLdapContainer;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.lldap.LldapDevServicesAutoConfiguration.LldapDevServicesRegistrar;
import io.arconia.dev.services.lldap.LldapDevServicesProperties.User;

/**
 * Auto-configuration for LLDAP Dev Services.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("lldap")
@EnableConfigurationProperties(LldapDevServicesProperties.class)
@Import(LldapDevServicesRegistrar.class)
public final class LldapDevServicesAutoConfiguration {

    static final String SERVICE_NAME = "lldap";

    static final int LDAP_PORT = 3890;

    static final int UI_PORT = 17170;

    static ArconiaLldapContainer createContainer(LldapDevServicesProperties properties) {
        return new ArconiaLldapContainer(properties, initializer(properties));
    }

    /**
     * What brings an LLDAP container to the state the application needs, whether the
     * application started it or discovered it: the administrator password, and the configured
     * users with their groups.
     */
    static ThrowingConsumer<ContainerState> initializer(LldapDevServicesProperties properties) {
        Map<String,User> users = LldapUsers.resolve(properties);
        return container -> {
            ArconiaLldapContainer configuration = configuration(properties);
            LldapUsers.initializeAdminPassword(container, configuration);
            LldapUsers.create(container, users, configuration);
        };
    }

    /**
     * A container that is only asked how it would be configured, and is never started. The base DN
     * and the administrator credentials can be configured through the environment variables, so they are applied too.
     */
    static ArconiaLldapContainer configuration(LldapDevServicesProperties properties) {
        ArconiaLldapContainer container = createContainer(properties);
        container.withEnv(properties.getEnvironment());
        return container;
    }

    static class LldapDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(LldapDevServicesProperties.class);

            registry.registerDevService(service -> service
                    .name(SERVICE_NAME)
                    .title("LLDAP")
                    .description("Lightweight authentication server with a simplified LDAP interface for managing users and groups.")
                    .icon("book-user")
                    .properties(properties)
                    .container(LLdapContainer.class, () -> createContainer(properties))
                    .port(LDAP_PORT)
                    .additionalPort(UI_PORT, properties.getManagementConsolePort())
                    .link("LLDAP Console", UI_PORT)
                    .initializer(initializer(properties)));
        }

    }

}
