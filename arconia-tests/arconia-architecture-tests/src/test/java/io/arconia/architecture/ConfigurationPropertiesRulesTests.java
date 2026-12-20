package io.arconia.architecture;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import static io.arconia.architecture.RuleAssertions.assertViolation;

/**
 * Tests for {@link ConfigurationPropertiesRules}.
 */
class ConfigurationPropertiesRulesTests {

    @Test
    void unorderedMapIsReported() {
        assertViolation(ConfigurationPropertiesRules.propertiesKeepTheirOrder, UnorderedProperties.class,
                "java.util.HashMap.<init>()");
    }

    @Test
    void unorderedSetInNestedPropertiesIsReported() {
        assertViolation(ConfigurationPropertiesRules.propertiesKeepTheirOrder, UnorderedProperties.Nested.class,
                "java.util.HashSet.<init>()");
    }

    @Test
    void unorderedMapInNestedPropertiesOfAnotherTypeIsReported() {
        assertViolation(ConfigurationPropertiesRules.propertiesKeepTheirOrder, UnorderedConfig.class,
                "UnorderedConfig.<init>()> calls constructor <java.util.HashMap.<init>()>", UnorderedProperties.class);
    }

    @ConfigurationProperties(prefix = "arconia.unordered")
    static class UnorderedProperties {

        Map<String, String> map = new HashMap<>();

        @NestedConfigurationProperty
        UnorderedConfig config = new UnorderedConfig();

        static class Nested {

            Set<String> set = new HashSet<>();

        }

    }

    static class UnorderedConfig {

        Map<String, String> map = new HashMap<>();

    }

}
