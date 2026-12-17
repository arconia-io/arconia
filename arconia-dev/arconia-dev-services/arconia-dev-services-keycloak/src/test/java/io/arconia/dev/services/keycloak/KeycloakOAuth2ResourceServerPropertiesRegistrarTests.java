package io.arconia.dev.services.keycloak;

import java.util.Objects;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.PropertySource;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.SupplierJwtDecoder;

import static io.arconia.dev.services.keycloak.KeycloakOAuth2ResourceServerPropertiesRegistrar.JWT_PROPERTY_PREFIX;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link KeycloakOAuth2ResourceServerPropertiesRegistrar}.
 */
class KeycloakOAuth2ResourceServerPropertiesRegistrarTests {

    // The property source the dev services add their dynamic properties to.
    private static final String DYNAMIC_PROPERTY_SOURCE_NAME = "Arconia Dev Services Dynamic Properties";

    private static final String ISSUER_URI_PROPERTY = JWT_PROPERTY_PREFIX + "issuer-uri";

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(RegistrarConfiguration.class)
            .withBean(KeycloakConnectionDetails.class, () -> new FixedConnectionDetails("http://localhost:8180", "arconia"));

    @Test
    void tokenPropertiesConfiguredByTheApplicationAreSupersededByTheDevService() {
        // Production configuration commonly names a key set, an audience or a signature algorithm
        // of its own. Left in place, any of them would reject every token the dev service issues,
        // and code reading the properties directly would see an issuer that is not running.
        contextRunner
                .withPropertyValues(
                        JWT_PROPERTY_PREFIX + "issuer-uri=https://idp.example.com/realms/production",
                        JWT_PROPERTY_PREFIX + "jwk-set-uri=https://idp.example.com/realms/production/certs",
                        JWT_PROPERTY_PREFIX + "jws-algorithms[0]=ES256",
                        JWT_PROPERTY_PREFIX + "audiences[0]=orders-api",
                        JWT_PROPERTY_PREFIX + "audiences[1]=billing-api")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var environment = context.getEnvironment();
                    assertThat(environment.getProperty(ISSUER_URI_PROPERTY))
                            .isEqualTo("http://localhost:8180/realms/arconia");
                    assertThat(environment.getProperty(JWT_PROPERTY_PREFIX + "jwk-set-uri")).isEmpty();

                    var jwt = Binder.get(environment)
                            .bindOrCreate("spring.security.oauth2.resourceserver", OAuth2ResourceServerProperties.class)
                            .getJwt();
                    assertThat(jwt.getAudiences()).isEmpty();
                });
    }

    @Test
    void jwtDecoderReadsTheKeySetAndAlgorithmsFromTheIssuer() {
        // With the key set URI cleared, Spring Boot configures the decoder from the issuer, which
        // reads the key set and the signature algorithms from the provider, ignoring the ones the
        // application configures for production.
        contextRunner
                .withConfiguration(AutoConfigurations.of(OAuth2ResourceServerAutoConfiguration.class))
                .withPropertyValues(
                        JWT_PROPERTY_PREFIX + "jwk-set-uri=https://idp.example.com/realms/production/certs",
                        JWT_PROPERTY_PREFIX + "jws-algorithms[0]=ES256")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).getBean(JwtDecoder.class).isInstanceOf(SupplierJwtDecoder.class);
                });
    }

    @Test
    void dynamicPropertySourceTakesPrecedenceOverTheApplicationConfiguration() {
        contextRunner
                .withPropertyValues(ISSUER_URI_PROPERTY + "=https://issuer.example.com/realms/mine")
                .run(context -> {
                    assertThat(context).hasNotFailed();

                    var propertySources = context.getEnvironment().getPropertySources();
                    PropertySource<?> userProvided = null;
                    for (PropertySource<?> propertySource : propertySources) {
                        if (!DYNAMIC_PROPERTY_SOURCE_NAME.equals(propertySource.getName())
                                && propertySource.containsProperty(ISSUER_URI_PROPERTY)) {
                            userProvided = propertySource;
                            break;
                        }
                    }
                    assertThat(userProvided)
                            .withFailMessage("the user-provided issuer URI never reached the environment")
                            .isNotNull();
                    assertThat(propertySources.precedenceOf(
                            Objects.requireNonNull(propertySources.get(DYNAMIC_PROPERTY_SOURCE_NAME))))
                            .isLessThan(propertySources.precedenceOf(userProvided));
                });
    }

    @Configuration(proxyBeanMethods = false)
    @Import(KeycloakOAuth2ResourceServerPropertiesRegistrar.class)
    static class RegistrarConfiguration {
    }

    private record FixedConnectionDetails(String authServerUrl, String realm) implements KeycloakConnectionDetails {

        @Override
        public String getAuthServerUrl() {
            return authServerUrl;
        }

        @Override
        public String getRealm() {
            return realm;
        }

    }

}
