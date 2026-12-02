package io.arconia.observation.opentelemetry.ai.shared;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link GenAiConventionsConverter}.
 */
class GenAiConventionsConverterTests {

    // toSpanName

    @Test
    void toSpanNameShouldAddModel() {
        assertThat(GenAiConventionsConverter.toSpanName("chat", "gpt-5")).isEqualTo("chat gpt-5");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", " " })
    void toSpanNameShouldUseOperationNameWithoutModel(String model) {
        assertThat(GenAiConventionsConverter.toSpanName("chat", model)).isEqualTo("chat");
    }

    // toProviderName

    @ParameterizedTest
    @CsvSource({
            "ANTHROPIC, anthropic",
            "BEDROCK_CONVERSE, aws.bedrock",
            "DEEPSEEK, deepseek",
            "google_genai, gcp.gen_ai",
            "MISTRAL_AI, mistral_ai",
            "OPENAI, openai",
            "VERTEX_AI, gcp.vertex_ai",
            "anthropic, anthropic",
            "' ANTHROPIC ', anthropic",
            "'\tOPENAI\n', openai"
    })
    void toProviderNameShouldConvertValidValues(String input, String expected) {
        String result = GenAiConventionsConverter.toProviderName(input);
        assertThat(result).isEqualTo(expected);
    }

    @Test
    void toProviderNameShouldReturnInputForUnknownProvider() {
        String result = GenAiConventionsConverter.toProviderName("unknown_provider");
        assertThat(result).isEqualTo("unknown_provider");
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = { " ", "  " })
    void toProviderNameShouldThrowExceptionForEmptyInput(String input) {
        assertThatThrownBy(() -> GenAiConventionsConverter.toProviderName(input))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("aiProvider cannot be null or empty");
    }

    // toOpenLitOperationName

    @ParameterizedTest
    @CsvSource({
            "TEXT_TO_SPEECH, audio",
            "TRANSCRIPTION, speech_to_text",
            "CHAT, chat",
            "DECISION, decision",
            "IMAGE, image"
    })
    void toOpenLitOperationNameShouldConvertValidValues(String input, String expected) {
        assertThat(GenAiConventionsConverter.toOpenLitOperationName(input)).isEqualTo(expected);
    }

    // toOpenLitProviderName

    @ParameterizedTest
    @CsvSource({
            "google_genai, gcp.gemini",
            "VERTEX_AI, gcp.vertex_ai"
    })
    void toOpenLitProviderNameShouldConvertValidValues(String input, String expected) {
        String result = GenAiConventionsConverter.toOpenLitProviderName(input);
        assertThat(result).isEqualTo(expected);
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = { " ", "  " })
    void toOpenLitProviderNameShouldThrowExceptionForEmptyInput(String input) {
        assertThatThrownBy(() -> GenAiConventionsConverter.toOpenLitProviderName(input))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("aiProvider cannot be null or empty");
    }

    // toOperationName

    @ParameterizedTest
    @CsvSource({
            "CHAT, chat",
            "EMBEDDING, embeddings",
            "IMAGE, image",
            "TEXT_COMPLETION, text_completion",
            "FRAMEWORK, framework",
            "EXECUTE_TOOL, execute_tool",
            "chat, chat",
            "embedding, embeddings",
            "' CHAT ', chat",
            "'\tEMBEDDING\n', embeddings"
    })
    void toOperationNameShouldConvertValidValues(String input, String expected) {
        String result = GenAiConventionsConverter.toOperationName(input);
        assertThat(result).isEqualTo(expected);
    }

    @Test
    void toOperationNameShouldReturnInputForUnknownOperation() {
        String result = GenAiConventionsConverter.toOperationName("unknown_operation");
        assertThat(result).isEqualTo("unknown_operation");
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = { " ", "  " })
    void toOperationNameShouldThrowExceptionForEmptyInput(String input) {
        assertThatThrownBy(() -> GenAiConventionsConverter.toOperationName(input))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("aiOperationType cannot be null or empty");
    }

    // toLangSmithProviderName

    @ParameterizedTest
    @CsvSource({
            "ANTHROPIC, anthropic",
            "google_genai, google",
            "OPENAI, openai",
            "VERTEX_AI, gcp.vertex_ai"
    })
    void toLangSmithProviderNameShouldConvertValidValues(String input, String expected) {
        String result = GenAiConventionsConverter.toLangSmithProviderName(input);
        assertThat(result).isEqualTo(expected);
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = { " ", "  " })
    void toLangSmithProviderNameShouldThrowExceptionForEmptyInput(String input) {
        assertThatThrownBy(() -> GenAiConventionsConverter.toLangSmithProviderName(input))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("aiProvider cannot be null or empty");
    }

    // toLangSmithSpanKind

    @ParameterizedTest
    @CsvSource({
            "CHAT, llm",
            "TEXT_COMPLETION, llm",
            "EMBEDDING, embedding",
            "IMAGE, llm",
            "DECISION, llm",
            "TEXT_TO_SPEECH, llm",
            "TRANSCRIPTION, llm",
            "EXECUTE_TOOL, tool",
            "FRAMEWORK, chain",
            "chat, llm",
            "embedding, embedding",
            "' CHAT ', llm",
            "'\tEMBEDDING\n', embedding"
    })
    void toLangSmithSpanKindShouldConvertValidValues(String input, String expected) {
        String result = GenAiConventionsConverter.toLangSmithSpanKind(input);
        assertThat(result).isEqualTo(expected);
    }

    @Test
    void toLangSmithSpanKindShouldReturnChainForUnknownOperation() {
        String result = GenAiConventionsConverter.toLangSmithSpanKind("unknown_operation");
        assertThat(result).isEqualTo("chain");
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = { " ", "  " })
    void toLangSmithSpanKindShouldThrowExceptionForEmptyInput(String input) {
        assertThatThrownBy(() -> GenAiConventionsConverter.toLangSmithSpanKind(input))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("aiOperationType cannot be null or empty");
    }


    @ParameterizedTest
    @CsvSource({
            "STOP, stop",
            "LENGTH, length",
            "TOOL_CALLS, tool_call",
            "CONTENT_FILTER, content_filter",
            "end_turn, stop",
            "stop_sequence, stop",
            "max_tokens, length",
            "tool_use, tool_call",
            "MAX_TOKENS, length",
            "SAFETY, content_filter",
            "error, error",
            "' stop ', stop"
    })
    void toFinishReasonShouldConvertWellKnownValues(String input, String expected) {
        assertThat(GenAiConventionsConverter.toFinishReason(input)).isEqualTo(expected);
    }

    @Test
    void toFinishReasonShouldReturnInputForUnknownValue() {
        assertThat(GenAiConventionsConverter.toFinishReason("OTHER")).isEqualTo("OTHER");
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = { " ", "  " })
    void toFinishReasonShouldThrowExceptionForEmptyInput(String input) {
        assertThatThrownBy(() -> GenAiConventionsConverter.toFinishReason(input))
                .isInstanceOf(IllegalArgumentException.class);
    }

}
