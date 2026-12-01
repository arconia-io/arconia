package io.arconia.observation.openinference.ai;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link OpenInferenceConventionsConverters}.
 */
class OpenInferenceConventionsConvertersTests {

    @ParameterizedTest
    @CsvSource({
            "ANTHROPIC, anthropic",
            "BEDROCK_CONVERSE, aws",
            "DEEPSEEK, deepseek",
            "google_genai, google",
            "MISTRAL_AI, mistralai",
            "OPENAI, openai",
            "VERTEX_AI, google",
            "OLLAMA, ollama",
            "anthropic, anthropic",
            "bedrock_converse, aws",
            "' ANTHROPIC ', anthropic",
            "'\tOPENAI\n', openai"
    })
    void toLlmProviderShouldConvertValidValues(String input, String expected) {
        String result = OpenInferenceConventionsConverters.toLlmProvider(input);
        assertThat(result).isEqualTo(expected);
    }

    @Test
    void toLlmProviderShouldReturnInputForUnknownProvider() {
        String result = OpenInferenceConventionsConverters.toLlmProvider("unknown_provider");
        assertThat(result).isEqualTo("unknown_provider");
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = { " ", "  " })
    void toLlmProviderShouldThrowExceptionForEmptyInput(String input) {
        assertThatThrownBy(() -> OpenInferenceConventionsConverters.toLlmProvider(input))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("aiProvider cannot be null or empty");
    }

    @ParameterizedTest
    @CsvSource({
            "ANTHROPIC, anthropic",
            "BEDROCK_CONVERSE, amazon",
            "DEEPSEEK, deepseek",
            "google_genai, vertexai",
            "MISTRAL_AI, mistralai",
            "OPENAI, openai",
            "OLLAMA, ollama",
            "anthropic, anthropic",
            "mistral_ai, mistralai",
            "' ANTHROPIC ', anthropic",
            "'\tOPENAI\n', openai"
    })
    void toLlmSystemShouldConvertValidValues(String input, String expected) {
        String result = OpenInferenceConventionsConverters.toLlmSystem(input);
        assertThat(result).isEqualTo(expected);
    }

    @Test
    void toLlmSystemShouldReturnInputForUnknownProvider() {
        String result = OpenInferenceConventionsConverters.toLlmSystem("unknown_provider");
        assertThat(result).isEqualTo("unknown_provider");
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = { " ", "  " })
    void toLlmSystemShouldThrowExceptionForEmptyInput(String input) {
        assertThatThrownBy(() -> OpenInferenceConventionsConverters.toLlmSystem(input))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("aiProvider cannot be null or empty");
    }

    @ParameterizedTest
    @CsvSource({
            "systemone, typesafe, typesafe",
            "openai, openai, openai",
            "ollama, typesafe, ollama",
            "unknown_provider, unknown_provider, unknown_provider"
    })
    void toDecisionSystemAndProviderShouldFollowTheSpecification(String input, String system, String provider) {
        assertThat(OpenInferenceConventionsConverters.toDecisionSystem(input)).isEqualTo(system);
        assertThat(OpenInferenceConventionsConverters.toDecisionProvider(input)).isEqualTo(provider);
    }

}
