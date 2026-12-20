package io.arconia.dev.services.lldap;

import org.springframework.boot.ldap.autoconfigure.LdapConnectionDetails;
import org.testcontainers.ldap.LLdapContainer;

import io.arconia.dev.services.core.registration.DiscoveredContainer;
import io.arconia.dev.services.core.registration.DiscoveredContainerConnectionDetailsFactory;

/**
 * Provides the {@link LdapConnectionDetails} for connecting to an LLDAP dev service
 * running in a container discovered from another application.
 */
class LldapDiscoveredContainerConnectionDetailsFactory extends DiscoveredContainerConnectionDetailsFactory<LdapConnectionDetails> {

    LldapDiscoveredContainerConnectionDetailsFactory() {
        super(LldapDevServicesAutoConfiguration.SERVICE_NAME);
    }

    @Override
    protected LdapConnectionDetails getDiscoveredContainerConnectionDetails(DiscoveredContainer container) {
        return new LldapDiscoveredConnectionDetails(container);
    }

    private static final class LldapDiscoveredConnectionDetails implements LdapConnectionDetails {

        private final String url;

        private final String baseDn;

        private final String username;

        private final String password;

        private LldapDiscoveredConnectionDetails(DiscoveredContainer container) {
            LldapDevServicesProperties properties = container.getProperties(LldapDevServicesProperties.class);
            LLdapContainer configuration = LldapDevServicesAutoConfiguration.configuration(properties);
            this.url = "ldap://%s:%d".formatted(container.getHost(), container.getMappedPort(LldapDevServicesAutoConfiguration.LDAP_PORT));
            this.baseDn = configuration.getBaseDn();
            this.username = configuration.getUser();
            this.password = configuration.getPassword();
        }

        @Override
        public String[] getUrls() {
            return new String[] { url };
        }

        @Override
        public String getBase() {
            return baseDn;
        }

        @Override
        public String getUsername() {
            return username;
        }

        @Override
        public String getPassword() {
            return password;
        }

    }

}
