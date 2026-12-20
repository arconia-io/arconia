package io.arconia.dev.services.lldap;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLabels;
import io.arconia.dev.services.core.registration.DiscoveredContainer;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link LldapDiscoveredContainerConnectionDetailsFactory}.
 */
class LldapDiscoveredContainerConnectionDetailsFactoryTests {

    private static final String HOST = "docker.host";

    private static final int MAPPED_PORT = 49152;

    private final LldapDiscoveredContainerConnectionDetailsFactory factory = new LldapDiscoveredContainerConnectionDetailsFactory();

    @Test
    void connectionDetailsUseTheDefaultConfiguration() {
        var connectionDetails = factory.getConnectionDetails(discoveredContainer(new LldapDevServicesProperties()));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getUrls()).containsExactly("ldap://docker.host:49152");
        assertThat(connectionDetails.getBase()).isEqualTo("dc=arconia,dc=io");
        assertThat(connectionDetails.getPassword()).isEqualTo("arconia");
    }

    @Test
    void connectionDetailsUseTheConfiguredProperties() {
        var properties = new LldapDevServicesProperties();
        properties.setBaseDn("dc=acme,dc=org");
        properties.setUsername("root");
        properties.setPassword("secret");

        var connectionDetails = factory.getConnectionDetails(discoveredContainer(properties));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getBase()).isEqualTo("dc=acme,dc=org");
        assertThat(connectionDetails.getUsername()).isEqualTo("cn=root,ou=people,dc=acme,dc=org");
        assertThat(connectionDetails.getPassword()).isEqualTo("secret");
    }

    @Test
    void connectionDetailsUseTheConfigurationSetThroughTheEnvironment() {
        var properties = new LldapDevServicesProperties();
        properties.setEnvironment(Map.of("LLDAP_LDAP_BASE_DN", "dc=acme,dc=org", "LLDAP_LDAP_USER_PASS", "secret-password"));

        var connectionDetails = factory.getConnectionDetails(discoveredContainer(properties));

        assertThat(connectionDetails).isNotNull();
        assertThat(connectionDetails.getBase()).isEqualTo("dc=acme,dc=org");
        assertThat(connectionDetails.getUsername()).isEqualTo("cn=arconia,ou=people,dc=acme,dc=org");
        assertThat(connectionDetails.getPassword()).isEqualTo("secret-password");
    }

    private static DiscoveredContainer discoveredContainer(LldapDevServicesProperties properties) {
        return DiscoveredContainer.builder().containerInfo(ContainerInfo.builder()
                .id("abc123")
                .imageName("lldap/lldap:latest")
                .ports(List.of(new ContainerInfo.ContainerPort("0.0.0.0", LldapDevServicesAutoConfiguration.LDAP_PORT, MAPPED_PORT, "tcp")))
                .labels(Map.of(DevServiceLabels.NAME, LldapDevServicesAutoConfiguration.SERVICE_NAME))
                .state("running")
                .status("running")
                .build()).host(HOST).properties(properties).build();
    }

}
