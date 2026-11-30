package io.arconia.dev.services.keycloak;

import java.util.List;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;
import io.arconia.dev.services.core.registration.DevServiceCategories;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;
import io.arconia.dev.services.keycloak.KeycloakDevServicesAutoConfiguration.KeycloakDevServicesRegistrar;

/**
 * Auto-configuration for Keycloak Dev Services.
 */
@AutoConfiguration(before = ServiceConnectionAutoConfiguration.class)
@ConditionalOnDevServicesEnabled("keycloak")
@EnableConfigurationProperties(KeycloakDevServicesProperties.class)
@Import(KeycloakDevServicesRegistrar.class)
public final class KeycloakDevServicesAutoConfiguration {

    static class KeycloakDevServicesRegistrar extends DevServicesRegistrar {

        @Override
        protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
            var properties = bindProperties(KeycloakDevServicesProperties.CONFIG_PREFIX, KeycloakDevServicesProperties.class);

            registry.registerDevService(service -> {
                service
                    .name("keycloak")
                    .title("Keycloak")
                    .description("Open-source identity and access management server for single sign-on with OAuth2 and OpenID Connect.")
                    .icon("key-round")
                    .category(DevServiceCategories.OIDC)
                    .properties(properties)
                    .container(ArconiaKeycloakContainer.class, () -> new ArconiaKeycloakContainer(properties))
                    .port(ArconiaKeycloakContainer.HTTP_PORT)
                    .discovery(KeycloakConnectionDetails.class, container -> new KeycloakDiscoveredConnectionDetails(container, properties))
                    .link("Keycloak Admin Console", ArconiaKeycloakContainer.HTTP_PORT, "/admin");
                // With several realms, each link says which realm it is for, to tell them apart.
                List<String> realms = KeycloakRealmMetadata.resolveRealmNames(properties);
                for (String realm : realms) {
                    String label = (realms.size() == 1) ? "OpenID Connect Issuer" : "OpenID Connect Issuer (%s)".formatted(realm);
                    service.link(label, ArconiaKeycloakContainer.HTTP_PORT, "/realms/" + realm);
                }
            });
        }

    }

}
