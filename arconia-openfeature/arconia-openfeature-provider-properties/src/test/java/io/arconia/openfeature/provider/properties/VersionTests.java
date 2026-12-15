package io.arconia.openfeature.provider.properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link Version}.
 */
class VersionTests {

    @Test
    void whenNumbersDifferThenTheyAreComparedAsNumbers() {
        assertThat(Version.parse("2.10.0")).isGreaterThan(Version.parse("2.9.9"));
        assertThat(Version.parse("1.0.0")).isLessThan(Version.parse("2.0.0"));
    }

    @Test
    void whenTrailingNumbersMissingThenTheyCountAsZero() {
        assertThat(Version.parse("2.4")).isEqualByComparingTo(Version.parse("2.4.0"));
        assertThat(Version.parse("2.4")).isLessThan(Version.parse("2.4.1"));
    }

    @Test
    void versionsThatCompareAsEqualAreEqual() {
        assertThat(Version.parse("2.4")).isEqualTo(Version.parse("2.4.0")).hasSameHashCodeAs(Version.parse("2.4.0"));
        assertThat(Version.parse("0")).isEqualTo(Version.parse("0.0")).hasSameHashCodeAs(Version.parse("0.0"));
        assertThat(Version.parse("2.4")).isNotEqualTo(Version.parse("2.4.1"));
    }

    @Test
    void whenQualifierPresentThenItIsIgnored() {
        assertThat(Version.parse("2.4.0-SNAPSHOT")).isEqualByComparingTo(Version.parse("2.4.0"));
        assertThat(Version.parse(" 2.4.0+build.5 ")).isEqualByComparingTo(Version.parse("2.4.0"));
        assertThat(Version.parse("2.4.0-RC1")).hasToString("2.4.0");
        assertThat(Version.parse("2.4.0.RELEASE")).hasToString("2.4.0");
        assertThat(Version.parse("1.0.Final")).hasToString("1.0");
    }

    @ParameterizedTest
    @ValueSource(strings = { "latest", "2..4", "2.x", "-1.0", "2.4.", "1.3000000000.0", "2.4.0RC1" })
    void whenNotMadeOfNumbersThenThrow(String text) {
        assertThatThrownBy(() -> Version.parse(text))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("'%s' is not a valid version".formatted(text));
    }

}
