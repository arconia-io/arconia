package io.arconia.dev.services.lldap;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.arconia.dev.services.lldap.LldapDevServicesProperties.User;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link LldapUsers}.
 */
class LldapUsersTests {

    private final LldapDevServicesProperties properties = new LldapDevServicesProperties();

    @Test
    void defaultUsersWhenNoneAreConfigured() {
        assertThat(LldapUsers.resolve(properties)).containsOnlyKeys("isabella", "bjorn");
    }

    @Test
    void configuredUsersReplaceTheDefaultOnes() {
        properties.setUsers(Map.of("daniel", user("daniel-password", "editor")));

        assertThat(LldapUsers.resolve(properties)).containsOnlyKeys("daniel");
    }

    @Test
    void usernameMustBeValid() {
        properties.setUsers(Map.of("Daniel", user("daniel-password")));

        assertThatThrownBy(() -> LldapUsers.resolve(properties))
                .hasMessageContaining("the username 'Daniel' in 'arconia.dev.services.lldap.users'");
    }

    @Test
    void passwordIsRequired() {
        properties.setUsers(Map.of("daniel", user("")));

        assertThatThrownBy(() -> LldapUsers.resolve(properties))
                .hasMessageContaining("set 'arconia.dev.services.lldap.users.daniel.password'");
    }

    @Test
    void groupMustNotBeEmpty() {
        properties.setUsers(Map.of("daniel", user("daniel-password", " ")));

        assertThatThrownBy(() -> LldapUsers.resolve(properties))
                .hasMessageContaining("a group of the user 'daniel'");
    }

    private static User user(String password, String... groups) {
        User user = new User();
        user.setPassword(password);
        user.setGroups(List.of(groups));
        return user;
    }

}
