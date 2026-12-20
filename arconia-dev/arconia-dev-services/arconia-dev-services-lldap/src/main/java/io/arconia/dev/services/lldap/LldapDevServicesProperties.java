package io.arconia.dev.services.lldap;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import io.arconia.dev.services.api.config.DevServicesProperties;
import io.arconia.dev.services.api.config.ResourceMapping;
import io.arconia.dev.services.api.config.ReuseStrategy;
import io.arconia.dev.services.api.config.VolumeMapping;

/**
 * Properties for the LLDAP Dev Services.
 */
@ConfigurationProperties(prefix = LldapDevServicesProperties.CONFIG_PREFIX)
public class LldapDevServicesProperties implements DevServicesProperties {

    public static final String CONFIG_PREFIX = "arconia.dev.services.lldap";

    /**
     * Whether the dev service is enabled.
     */
    private boolean enabled = true;

    /**
     * Full name of the container image used in the dev service.
     */
    private String imageName = "lldap/lldap:v0.6-alpine";

    /**
     * Environment variables to set in the service.
     */
    private Map<String,String> environment = new LinkedHashMap<>();

    /**
     * Additional hostnames the dev service container is reachable by on the shared network,
     * next to the name of the dev service. Only applicable when the shared network is enabled.
     */
    private List<String> networkAliases = new ArrayList<>();

    /**
     * Fixed port for exposing the LDAP port to the host.
     * When it's 0 (default), a random available port is assigned dynamically.
     */
    private int port = 0;

    /**
     * Resources from the classpath or host filesystem to copy into the container.
     * They can be files or directories that will be copied to the specified
     * destination path inside the container at startup and are immutable (read-only).
     */
    private List<ResourceMapping> resources = new ArrayList<>();

    /**
     * Strategy for reusing a running container for the dev service across applications or restarts.
     * Only applicable in dev mode.
     */
    private ReuseStrategy reuseStrategy = ReuseStrategy.NONE;

    /**
     * Maximum waiting time for the service to start, counted from the container start.
     */
    private Duration startupTimeout = Duration.ofSeconds(60);

    /**
     * Files or directories to mount from the host filesystem into the container.
     * They are mounted at the specified destination path inside the container
     * at startup and are mutable (read-write). Changes in either the host
     * or the container will be immediately reflected in the other.
     */
    private List<VolumeMapping> volumes = new ArrayList<>();

    /**
     * Fixed port for exposing the LLDAP Management Console to the host.
     * When it's 0 (default), a random available port is assigned dynamically.
     */
    private int managementConsolePort = 0;

    /**
     * Username of the LLDAP administrator, which the application connects with.
     */
    private String username = "arconia";

    /**
     * Password of the LLDAP administrator, which the application connects with.
     */
    private String password = "arconia";

    /**
     * Base DN of the directory.
     */
    private String baseDn = "dc=arconia,dc=io";

    /**
     * Users to create in LLDAP, by username. Defaults to `isabella` (groups `admin` and
     * `user`) and `bjorn` (group `user`), each with their username as the password.
     */
    private Map<String,User> users = new LinkedHashMap<>();

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public String getImageName() {
        return imageName;
    }

    public void setImageName(String imageName) {
        this.imageName = imageName;
    }

    @Override
    public Map<String, String> getEnvironment() {
        return environment;
    }

    public void setEnvironment(Map<String, String> environment) {
        this.environment = environment;
    }

    @Override
    public List<String> getNetworkAliases() {
        return networkAliases;
    }

    public void setNetworkAliases(List<String> networkAliases) {
        this.networkAliases = networkAliases;
    }

    @Override
    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    @Override
    public List<ResourceMapping> getResources() {
        return resources;
    }

    public void setResources(List<ResourceMapping> resources) {
        this.resources = resources;
    }

    @Override
    public ReuseStrategy getReuseStrategy() {
        return reuseStrategy;
    }

    public void setReuseStrategy(ReuseStrategy reuseStrategy) {
        this.reuseStrategy = reuseStrategy;
    }

    @Override
    public Duration getStartupTimeout() {
        return startupTimeout;
    }

    public void setStartupTimeout(Duration startupTimeout) {
        this.startupTimeout = startupTimeout;
    }

    @Override
    public List<VolumeMapping> getVolumes() {
        return volumes;
    }

    public void setVolumes(List<VolumeMapping> volumes) {
        this.volumes = volumes;
    }

    public int getManagementConsolePort() {
        return managementConsolePort;
    }

    public void setManagementConsolePort(int managementConsolePort) {
        this.managementConsolePort = managementConsolePort;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getBaseDn() {
        return baseDn;
    }

    public void setBaseDn(String baseDn) {
        this.baseDn = baseDn;
    }

    public Map<String,User> getUsers() {
        return users;
    }

    public void setUsers(Map<String,User> users) {
        this.users = users;
    }

    /**
     * A user to create in LLDAP.
     */
    public static class User {

        /**
         * Password of the user.
         */
        private String password = "";

        /**
         * Groups the user is a member of.
         */
        private List<String> groups = new ArrayList<>();

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public List<String> getGroups() {
            return groups;
        }

        public void setGroups(List<String> groups) {
            this.groups = groups;
        }

    }

}
