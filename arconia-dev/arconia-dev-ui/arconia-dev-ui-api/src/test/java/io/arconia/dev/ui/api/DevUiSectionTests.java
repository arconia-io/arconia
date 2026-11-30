package io.arconia.dev.ui.api;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevUiSection}.
 */
class DevUiSectionTests {

    @Test
    void configurationSectionComesAfterThePagesWithTheDefaultOrder() {
        assertThat(DevUiSection.CONFIGURATION.getId()).isEqualTo("configuration");
        assertThat(DevUiSection.CONFIGURATION.getTitle()).isEqualTo("Configuration");
        assertThat(DevUiSection.CONFIGURATION.getIcon()).isEqualTo("sliders-horizontal");
        assertThat(DevUiSection.CONFIGURATION.getOrder()).isPositive();
        assertThat(DevUiSection.CONFIGURATION).hasToString("Configuration");
    }

}
