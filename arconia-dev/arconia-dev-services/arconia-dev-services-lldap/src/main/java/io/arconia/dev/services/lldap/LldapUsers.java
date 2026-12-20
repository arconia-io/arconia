package io.arconia.dev.services.lldap;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import javax.naming.AuthenticationException;
import javax.naming.Context;
import javax.naming.NamingException;
import javax.naming.directory.InitialDirContext;
import javax.naming.directory.SearchControls;

import org.springframework.boot.json.JsonWriter;
import org.springframework.util.Assert;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.images.builder.Transferable;

import io.arconia.dev.services.lldap.LldapDevServicesProperties.User;

/**
 * Creates the users the application needs in an LLDAP container, and the groups they belong to,
 * whether the application started the container or discovered it.
 */
final class LldapUsers {

    private static final Pattern USERNAME = Pattern.compile("[a-z0-9._-]+");

    private static final JsonWriter<Map<String,Object>> JSON_WRITER = JsonWriter.standard();

    private LldapUsers() {
    }

    /**
     * The configured users, or the two default users when none are configured.
     */
    static Map<String,User> resolve(LldapDevServicesProperties properties) {
        Map<String,User> users = properties.getUsers();
        if (users.isEmpty()) {
            users = new LinkedHashMap<>();
            users.put("isabella", defaultUser("isabella", "admin", "user"));
            users.put("bjorn", defaultUser("bjorn", "user"));
        }
        validate(users);
        return users;
    }

    private static User defaultUser(String username, String... groups) {
        User user = new User();
        user.setPassword(username);
        user.setGroups(List.of(groups));
        return user;
    }

    private static void validate(Map<String,User> users) {
        users.forEach((username, user) -> {
            Assert.state(USERNAME.matcher(username).matches(),
                    () -> "the username '%s' in '%s.users' must consist of lower-case letters, digits, '.', '_' or '-'"
                            .formatted(username, LldapDevServicesProperties.CONFIG_PREFIX));
            Assert.hasText(user.getPassword(), () -> "the password of the user '%s' cannot be null or empty; set '%s.users.%s.password'"
                    .formatted(username, LldapDevServicesProperties.CONFIG_PREFIX, username));
            user.getGroups().forEach(group -> Assert.hasText(group, () -> "a group of the user '%s' cannot be null or empty"
                    .formatted(username)));
        });
    }

    /**
     * Replace the password LLDAP created the administrator with, unless it has been replaced
     * already or has been set through the environment variables.
     *
     * @param configuration how the container is configured, which doesn't need to be started
     */
    static void initializeAdminPassword(ContainerState container, ArconiaLldapContainer configuration) throws Exception {
        try {
            connect(container, configuration).close();
        }
        catch (AuthenticationException ex) {
            setPassword(container, configuration.getAdminUsername(), ArconiaLldapContainer.INITIAL_ADMIN_PASSWORD,
                    configuration.getAdminUsername(), configuration.getPassword());
        }
    }

    /**
     * Create the given users that don't exist yet. The existing ones are left as they are, since
     * another application sharing the container may rely on them.
     * <p>
     * LLDAP supports neither passwords nor group members in the entries added over LDAP, so the
     * users are created with the bootstrap script included in its image.
     *
     * @param configuration how the container is configured, which doesn't need to be started
     */
    static void create(ContainerState container, Map<String,User> users, ArconiaLldapContainer configuration) throws Exception {
        Map<String,User> missingUsers = new LinkedHashMap<>(users);
        missingUsers.keySet().removeAll(findUsernames(container, configuration));
        if (missingUsers.isEmpty()) {
            return;
        }

        // Several applications may run the script at the same time, each with its own files.
        String directory = "/tmp/arconia-" + UUID.randomUUID();
        container.copyFileToContainer(Transferable.of(groupsFile(missingUsers)), directory + "/groups/groups.json");
        container.copyFileToContainer(Transferable.of(usersFile(missingUsers)), directory + "/users/users.json");
        run(container, "create the users", "env",
                "LLDAP_ADMIN_USERNAME=" + configuration.getAdminUsername(),
                "LLDAP_ADMIN_PASSWORD=" + configuration.getPassword(),
                "GROUP_CONFIGS_DIR=" + directory + "/groups",
                "USER_CONFIGS_DIR=" + directory + "/users",
                "/app/bootstrap.sh");

        // The script only accepts passwords of at least 8 characters.
        for (Map.Entry<String,User> user : missingUsers.entrySet()) {
            setPassword(container, configuration.getAdminUsername(), configuration.getPassword(), user.getKey(), user.getValue().getPassword());
        }
    }

    private static Set<String> findUsernames(ContainerState container, ArconiaLldapContainer configuration) throws NamingException {
        var searchControls = new SearchControls();
        searchControls.setSearchScope(SearchControls.ONELEVEL_SCOPE);
        searchControls.setReturningAttributes(new String[] { "uid" });

        Set<String> usernames = new HashSet<>();
        var context = connect(container, configuration);
        try {
            var results = context.search("ou=people," + configuration.getBaseDn(), "(objectClass=person)", searchControls);
            while (results.hasMore()) {
                usernames.add((String) results.next().getAttributes().get("uid").get());
            }
        }
        finally {
            context.close();
        }
        return usernames;
    }

    private static InitialDirContext connect(ContainerState container, ArconiaLldapContainer configuration) throws NamingException {
        Properties environment = new Properties();
        environment.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.ldap.LdapCtxFactory");
        environment.put(Context.PROVIDER_URL, "ldap://%s:%d".formatted(container.getHost(),
                container.getMappedPort(LldapDevServicesAutoConfiguration.LDAP_PORT)));
        environment.put(Context.SECURITY_PRINCIPAL, configuration.getUser());
        environment.put(Context.SECURITY_CREDENTIALS, configuration.getPassword());
        return new InitialDirContext(environment);
    }

    private static void setPassword(ContainerState container, String adminUsername, String adminPassword, String username, String password) throws Exception {
        run(container, "set the password of the user '%s'".formatted(username), "/app/lldap_set_password",
                "--base-url", "http://localhost:" + LldapDevServicesAutoConfiguration.UI_PORT,
                "--admin-username=" + adminUsername,
                "--admin-password=" + adminPassword,
                "--username=" + username,
                "--password=" + password,
                "--bypass-password-policy");
    }

    private static String groupsFile(Map<String,User> users) {
        Set<String> groups = new LinkedHashSet<>();
        users.values().forEach(user -> groups.addAll(user.getGroups()));
        return groups.stream()
                .map(group -> JSON_WRITER.writeToString(Map.of("name", group)))
                .collect(Collectors.joining("\n"));
    }

    private static String usersFile(Map<String,User> users) {
        return users.entrySet().stream()
                .map(user -> JSON_WRITER.writeToString(Map.of(
                        "id", user.getKey(),
                        "email", user.getKey() + "@arconia.io",
                        "displayName", Character.toUpperCase(user.getKey().charAt(0)) + user.getKey().substring(1),
                        "groups", user.getValue().getGroups())))
                .collect(Collectors.joining("\n"));
    }

    private static void run(ContainerState container, String description, String... command) throws Exception {
        ExecResult result = container.execInContainer(command);
        if (result.getExitCode() != 0) {
            throw new IllegalStateException("Failed to %s in LLDAP: %s".formatted(description, result.getStderr().strip()));
        }
    }

}
