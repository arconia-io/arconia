package io.arconia.architecture;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationProperties;

import io.arconia.dev.services.api.config.DevServicesProperties;

import static io.arconia.architecture.RuleAssertions.assertViolation;

/**
 * Tests for {@link DevServicesRules}.
 */
class DevServicesRulesTests {

    @Test
    void missingCommonPropertyIsReported() {
        assertViolation(DevServicesRules.devServicesDeclareAllCommonProperties, IncompleteProperties.class,
                "doesn't declare getPort()");
    }

    @ConfigurationProperties(prefix = "arconia.dev.services.incomplete")
    static class IncompleteProperties implements DevServicesProperties {

        @Override
        public String getImageName() {
            return "incomplete";
        }

    }

}
