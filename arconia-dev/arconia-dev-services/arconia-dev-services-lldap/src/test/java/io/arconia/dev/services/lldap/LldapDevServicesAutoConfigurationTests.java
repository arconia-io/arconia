package io.arconia.dev.services.lldap;

import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;

import javax.naming.AuthenticationException;
import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.directory.InitialDirContext;

import org.junit.jupiter.api.Test;
import org.springframework.boot.ldap.autoconfigure.LdapConnectionDetails;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.ldap.LLdapContainer;

import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.tests.BaseDevServicesAutoConfigurationTests;
import io.arconia.dev.services.tests.DevServiceContainers;
import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * Tests for {@link LldapDevServicesAutoConfiguration}.
 */
class LldapDevServicesAutoConfigurationTests extends BaseDevServicesAutoConfigurationTests {

    LldapDevServicesAutoConfigurationTests() {
        super(LldapDevServicesAutoConfiguration.class, "lldap", LLdapContainer.class, LdapConnectionDetails.class);
    }

    @Override
    protected GenericContainer<?> createDiscoverableContainer(String ownerId) {
        LldapDevServicesProperties properties = new LldapDevServicesProperties();
        return asDiscoverableContainer(LldapDevServicesAutoConfiguration.createContainer(properties), properties, ownerId);
    }

    @Override
    protected Map<String, Integer> additionalFixedPortProperties() {
        return Map.of("management-console-port", LldapDevServicesAutoConfiguration.UI_PORT);
    }

    @Override
    protected void assertDiscoveredConnectionDetails(AssertableApplicationContext context, GenericContainer<?> discoveredContainer) {
        LLdapContainer lldapContainer = (LLdapContainer) discoveredContainer;
        LdapConnectionDetails connectionDetails = context.getBean(LdapConnectionDetails.class);
        assertThat(connectionDetails.getUrls()).containsExactly(lldapContainer.getLdapUrl());
        assertThat(connectionDetails.getBase()).isEqualTo(lldapContainer.getBaseDn());
        assertThat(connectionDetails.getUsername()).isEqualTo(lldapContainer.getUser());
        assertThat(connectionDetails.getPassword()).isEqualTo(lldapContainer.getPassword());
    }

    @Test
    void containerBootsWithDefaultCredentials() {
        var container = LldapDevServicesAutoConfiguration.createContainer(new LldapDevServicesProperties());

        assertThat(container.getEnvMap())
                .containsEntry("LLDAP_JWT_SECRET", ArconiaLldapContainer.JWT_SECRET)
                .containsEntry("LLDAP_LDAP_USER_PASS", ArconiaLldapContainer.INITIAL_ADMIN_PASSWORD);
        assertThat(container.getUser()).startsWith("cn=arconia,");
        assertThat(container.getPassword()).isEqualTo("arconia");
    }

    @Test
    void containerConfigurationChangesWithPassword() {
        var properties = new LldapDevServicesProperties();
        properties.setPassword("another-password");

        var defaultContainer = LldapDevServicesAutoConfiguration.createContainer(new LldapDevServicesProperties());
        var container = LldapDevServicesAutoConfiguration.createContainer(properties);

        assertThat(container.getEnvMap()).isNotEqualTo(defaultContainer.getEnvMap());
    }

    @Test
    @DisabledIfDockerUnavailable
    void devServiceLinksExposeManagementConsoleUrl() {
        contextRunnerWithContainerLifecycle()
                .run(context -> {
                    var container = context.getBean(getContainerClass());
                    List<DevServiceLink> links = context.getBean(DevServiceRegistration.class).getLinks();
                    assertThat(links).singleElement().satisfies(link -> {
                        assertThat(link.label()).isEqualTo("LLDAP Console");
                        assertThat(link.url()).isEqualTo(
                                "http://" + container.getHost() + ":" + container.getMappedPort(LldapDevServicesAutoConfiguration.UI_PORT));
                    });
                });
    }

    @Test
    @DisabledIfDockerUnavailable
    void administratorAndDefaultUsersCreated() {
        contextRunnerWithContainerLifecycle().run(context -> {
            var container = (LLdapContainer) context.getBean(getContainerClass());
            assertThat(groupsOf(container, "arconia", "arconia")).containsExactly("lldap_admin");
            assertThat(groupsOf(container, "isabella", "isabella")).containsExactly("admin", "user");
            assertThat(groupsOf(container, "bjorn", "bjorn")).containsExactly("user");
            assertThatExceptionOfType(AuthenticationException.class).isThrownBy(() -> groupsOf(container, "bjorn", "wrong"));
        });
    }

    @Test
    @DisabledIfDockerUnavailable
    void configuredAdministratorAndUsersReplaceTheDefaultOnes() {
        contextRunnerWithContainerLifecycle()
                .withPropertyValues(
                        "arconia.dev.services.%s.base-dn=dc=acme,dc=org".formatted(getServiceName()),
                        "arconia.dev.services.%s.username=root".formatted(getServiceName()),
                        "arconia.dev.services.%s.password=secret".formatted(getServiceName()),
                        "arconia.dev.services.%s.users.daniel.password=-p \"$1".formatted(getServiceName()),
                        "arconia.dev.services.%s.users.daniel.groups=editor,reader".formatted(getServiceName()),
                        "arconia.dev.services.%s.users.emma.password=emma".formatted(getServiceName()))
                .run(context -> {
                    var container = (LLdapContainer) context.getBean(getContainerClass());
                    assertThat(groupsOf(container, "root", "secret")).containsExactly("lldap_admin");
                    assertThat(groupsOf(container, "daniel", "-p \"$1")).containsExactly("editor", "reader");
                    assertThat(groupsOf(container, "emma", "emma")).isEmpty();
                    assertThatExceptionOfType(AuthenticationException.class).isThrownBy(() -> groupsOf(container, "isabella", "isabella"));
                });
    }

    @Test
    @DisabledIfDockerUnavailable
    void credentialsSetThroughTheEnvironment() {
        contextRunnerWithContainerLifecycle()
                .withPropertyValues(
                        "arconia.dev.services.%s.environment.LLDAP_LDAP_BASE_DN=dc=acme,dc=org".formatted(getServiceName()),
                        "arconia.dev.services.%s.environment.LLDAP_LDAP_USER_DN=root".formatted(getServiceName()),
                        "arconia.dev.services.%s.environment.LLDAP_LDAP_USER_PASS=secret-password".formatted(getServiceName()))
                .run(context -> {
                    var container = (LLdapContainer) context.getBean(getContainerClass());
                    assertThat(container.getUser()).isEqualTo("cn=root,ou=people,dc=acme,dc=org");
                    assertThat(groupsOf(container, "root", "secret-password")).containsExactly("lldap_admin");
                    assertThat(groupsOf(container, "bjorn", "bjorn")).containsExactly("user");
                });
    }

    @Test
    @DisabledIfDockerUnavailable
    void missingUsersCreatedInDiscoveredContainer() {
        DevServiceContainers.awaitNoDiscoverableContainer(getServiceName());
        try (var discoveredContainer = (LLdapContainer) createDiscoverableContainer("another-application")) {
            discoveredContainer.start();

            getContextRunner()
                    .withSystemProperties("arconia.bootstrap.mode=dev")
                    .withPropertyValues(
                            "arconia.dev.services.%s.reuse-strategy=framework".formatted(getServiceName()),
                            "arconia.dev.services.%s.users.daniel.password=daniel".formatted(getServiceName()),
                            "arconia.dev.services.%s.users.daniel.groups=user".formatted(getServiceName()),
                            "arconia.dev.services.%s.users.bjorn.password=changed".formatted(getServiceName()),
                            "arconia.dev.services.%s.users.bjorn.groups=admin".formatted(getServiceName()))
                    .run(context -> {
                        assertThat(context).doesNotHaveBean(getContainerClass());
                        assertThat(groupsOf(discoveredContainer, "daniel", "daniel")).containsExactly("user");
                        // The other application may rely on the users it created, so they don't change.
                        assertThat(groupsOf(discoveredContainer, "bjorn", "bjorn")).containsExactly("user");
                    });
        }
    }

    /**
     * Log in as the given user, and get the groups the user is a member of.
     */
    private static Set<String> groupsOf(LLdapContainer container, String username, String password) throws NamingException {
        String userDn = "uid=%s,ou=people,%s".formatted(username, container.getBaseDn());
        Properties environment = new Properties();
        environment.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.ldap.LdapCtxFactory");
        environment.put(Context.PROVIDER_URL, container.getLdapUrl());
        environment.put(Context.SECURITY_PRINCIPAL, userDn);
        environment.put(Context.SECURITY_CREDENTIALS, password);
        var context = new InitialDirContext(environment);
        try {
            Set<String> groups = new TreeSet<>();
            var memberOf = context.getAttributes(userDn, new String[] { "memberOf" }).get("memberOf");
            if (memberOf != null) {
                for (var values = memberOf.getAll(); values.hasMore();) {
                    groups.add(values.next().toString().replaceAll("cn=([^,]+),.*", "$1"));
                }
            }
            return groups;
        }
        finally {
            context.close();
        }
    }

}
