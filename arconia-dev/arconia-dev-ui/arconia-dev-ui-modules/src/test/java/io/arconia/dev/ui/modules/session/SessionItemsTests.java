package io.arconia.dev.ui.modules.session;

import java.time.Duration;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link SessionItems}. What the card shows for an application is tested
 * with the auto-configuration, which brings in the session support of Spring Boot.
 */
class SessionItemsTests {

    @ParameterizedTest
    @CsvSource({ "PT30M, 30 minutes", "PT1M, 1 minute", "PT1H, 1 hour", "PT36H, 36 hours", "PT90S, 90 seconds", "PT0S, 0 seconds" })
    void durationIsToldInTheLargestUnitThatTellsItWhole(Duration duration, String text) {
        assertThat(SessionItems.readable(duration)).isEqualTo(text);
    }

}
