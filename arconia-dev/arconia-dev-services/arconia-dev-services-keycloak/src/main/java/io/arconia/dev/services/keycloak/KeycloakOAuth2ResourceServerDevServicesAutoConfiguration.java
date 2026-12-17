package io.arconia.dev.services.keycloak;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken;

import io.arconia.dev.services.core.autoconfigure.ConditionalOnDevServicesEnabled;

/**
 * Auto-configuration wiring an OAuth2 Resource Server to the Keycloak Dev Service.
 */
@AutoConfiguration(after = KeycloakDevServicesAutoConfiguration.class,
        beforeName = "org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration")
@ConditionalOnDevServicesEnabled("keycloak")
@ConditionalOnClass(BearerTokenAuthenticationToken.class)
@ConditionalOnBooleanProperty(prefix = KeycloakDevServicesProperties.CONFIG_PREFIX + ".resource-server", name = "enabled", matchIfMissing = true)
@Import(KeycloakOAuth2ResourceServerPropertiesRegistrar.class)
public final class KeycloakOAuth2ResourceServerDevServicesAutoConfiguration {

}
