package io.arconia.core;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests for {@link ArconiaDocumentation}.
 */
class ArconiaDocumentationTests {

    @ParameterizedTest
    @ValueSource(strings = { "0.35.0", "1.0.0", "1.12.3" })
    void releaseVersionLinksToItsDocumentation(String version) {
        assertThat(ArconiaDocumentation.url("dev-services/postgresql/", version))
                .isEqualTo("https://docs.arconia.io/arconia/" + version + "/dev-services/postgresql/");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "0.35.0-SNAPSHOT", "1.0.0-M1", "1.0.0-RC1", "1.0", "" })
    void otherVersionLinksToTheLatestDocumentation(String version) {
        assertThat(ArconiaDocumentation.url("dev-services/postgresql/", version))
                .isEqualTo("https://docs.arconia.io/arconia/latest/dev-services/postgresql/");
    }

}
