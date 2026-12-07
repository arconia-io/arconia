package io.arconia.core.bootstrap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link BootstrapMode}.
 */
class BootstrapModeTests {

    @AfterEach
    void tearDown() {
        System.clearProperty(BootstrapMode.SYSTEM_PROPERTY);
    }

    @ParameterizedTest
    @CsvSource({ "dev, true, false", "test, false, true", "prod, false, false" })
    void isDevAndIsTestFollowTheMode(String mode, boolean dev, boolean test) {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, mode);

        assertThat(BootstrapMode.isDev()).isEqualTo(dev);
        assertThat(BootstrapMode.isTest()).isEqualTo(test);
    }

    @Test
    void environmentVariableMatchesSystemProperty() {
        assertThat(BootstrapMode.ENVIRONMENT_VARIABLE).isEqualTo(BootstrapMode.SYSTEM_PROPERTY.toUpperCase().replace('.', '_'));
    }

}
