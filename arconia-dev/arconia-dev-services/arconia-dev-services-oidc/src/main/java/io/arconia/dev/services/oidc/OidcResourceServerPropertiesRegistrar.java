package io.arconia.dev.services.oidc;

import org.springframework.core.env.Environment;

import io.arconia.core.annotations.Incubating;
import io.arconia.dev.services.core.registration.DevServicesRegistrar;
import io.arconia.dev.services.core.registration.DevServicesRegistry;

/**
 * Wires an OAuth2 Resource Server to the OpenID Connect provider described by the
 * {@link OidcConnectionDetails} bean, for a dev service to import from its own auto-configuration.
 * <p>
 * Spring Boot configures the resource server from properties only, so the wiring is expressed as
 * properties too. With {@code ConnectionDetails} support in Spring Boot's resource server
 * auto-configuration, all of this would reduce to publishing the connection details bean.
 */
@Incubating
public class OidcResourceServerPropertiesRegistrar extends DevServicesRegistrar {

    static final String JWT_PROPERTY_PREFIX = "spring.security.oauth2.resourceserver.jwt.";

    @Override
    protected void registerDevServices(DevServicesRegistry registry, Environment environment) {
        addDynamicProperty(JWT_PROPERTY_PREFIX + "issuer-uri", () -> connectionDetails().getIssuerUri());
        // Cleared, so that Spring Boot configures the decoder from the issuer alone: it then reads
        // the key set and the signature algorithms from the provider, whatever the realm signs
        // with, and the key set and algorithms an application configures for production don't apply.
        addDynamicProperty(JWT_PROPERTY_PREFIX + "jwk-set-uri", () -> "");
        // Cleared rather than left alone: the tokens issued by the dev service cannot carry the
        // audience an application expects in production, so validating it would reject every one
        // of them. An empty value takes precedence over a list configured elsewhere.
        addDynamicProperty(JWT_PROPERTY_PREFIX + "audiences", () -> "");
    }

    private OidcConnectionDetails connectionDetails() {
        return getBeanFactory().getBean(OidcConnectionDetails.class);
    }

}
