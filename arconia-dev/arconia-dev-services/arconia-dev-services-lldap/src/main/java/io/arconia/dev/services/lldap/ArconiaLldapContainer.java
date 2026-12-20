package io.arconia.dev.services.lldap;

import com.github.dockerjava.api.command.InspectContainerResponse;

import org.springframework.util.function.ThrowingConsumer;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.ldap.LLdapContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * An {@link LLdapContainer} configured for use with Arconia Dev Services.
 */
final class ArconiaLldapContainer extends LLdapContainer {

    static final String COMPATIBLE_IMAGE_NAME = "lldap/lldap";

    /**
     * The password LLDAP creates the administrator with, replaced by the configured one once the
     * container has started. LLDAP refuses to start with less than 8 characters.
     */
    static final String INITIAL_ADMIN_PASSWORD = "arconia-initial-password";

    private static final String ADMIN_USERNAME_VARIABLE = "LLDAP_LDAP_USER_DN";

    /**
     * Not read by LLDAP. It holds the configured password, which is applied after the container
     * starts, so that a container kept by Testcontainers is reused only with the same password.
     */
    private static final String CONFIGURED_PASSWORD_VARIABLE = "ARCONIA_ADMIN_PASSWORD";

    /**
     * The secret LLDAP signs its session tokens with, which it refuses to start without.
     * A fixed value, so that a container kept across restarts keeps its sessions valid.
     */
    static final String JWT_SECRET = "arconia-dev-services-lldap";

    private final LldapDevServicesProperties properties;

    private final ThrowingConsumer<ContainerState> initializer;

    ArconiaLldapContainer(LldapDevServicesProperties properties, ThrowingConsumer<ContainerState> initializer) {
        super(DockerImageName.parse(properties.getImageName()).asCompatibleSubstituteFor(COMPATIBLE_IMAGE_NAME));
        this.properties = properties;
        this.initializer = initializer;
        this.withEnv("LLDAP_JWT_SECRET", JWT_SECRET);
        this.withBaseDn(properties.getBaseDn());
        this.withEnv(ADMIN_USERNAME_VARIABLE, properties.getUsername());
        this.withUserPass(INITIAL_ADMIN_PASSWORD);
        this.withEnv(CONFIGURED_PASSWORD_VARIABLE, properties.getPassword());
    }

    String getAdminUsername() {
        return getEnvMap().getOrDefault(ADMIN_USERNAME_VARIABLE, properties.getUsername());
    }

    @Override
    public String getUser() {
        return "cn=%s,ou=people,%s".formatted(getAdminUsername(), getBaseDn());
    }

    /**
     * The password to connect with: the configured one, unless another one is set directly through
     * the environment variables.
     */
    @Override
    public String getPassword() {
        String password = super.getPassword();
        return INITIAL_ADMIN_PASSWORD.equals(password) ? properties.getPassword() : password;
    }

    @Override
    protected void containerIsStarted(InspectContainerResponse containerInfo) {
        super.containerIsStarted(containerInfo);
        initializer.accept(this);
    }

}
