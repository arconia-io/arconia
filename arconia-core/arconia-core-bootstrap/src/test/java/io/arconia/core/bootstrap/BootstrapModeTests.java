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
    @CsvSource({ "dev, DEV", "test, TEST", "prod, PROD" })
    void detectReturnsTheExplicitMode(String value, BootstrapMode expected) {
        System.setProperty(BootstrapMode.SYSTEM_PROPERTY, value);

        assertThat(BootstrapMode.detect()).isEqualTo(expected);
    }

    @Test
    void environmentVariableMatchesSystemProperty() {
        assertThat(BootstrapMode.ENVIRONMENT_VARIABLE).isEqualTo(BootstrapMode.SYSTEM_PROPERTY.toUpperCase().replace('.', '_'));
    }

}
