package io.arconia.observation.ai.provider;

import java.util.List;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.ai.audio.transcription.AudioTranscriptionOptions;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.mistralai.MistralAiChatOptions;
import org.springframework.ai.mistralai.MistralAiEmbeddingOptions;
import org.springframework.ai.mistralai.api.MistralAiApi.ChatCompletionRequest.ResponseFormat;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.openai.OpenAiAudioTranscriptionOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link AiProviderOptions}.
 */
class AiProviderOptionsTests {

    @Nested
    class GenericOptions {

        @Test
        void shouldReadNothingFromGenericOptions() {
            ChatOptions chatOptions = ChatOptions.builder().model("model").temperature(0.5).build();
            AudioTranscriptionOptions transcriptionOptions = () -> "model";

            assertThat(AiProviderOptions.seed(chatOptions)).isNull();
            assertThat(AiProviderOptions.choiceCount(chatOptions)).isNull();
            assertThat(AiProviderOptions.requestsJsonOutput(chatOptions)).isFalse();
            assertThat(AiProviderOptions.requestsSpeechOutput(chatOptions)).isFalse();
            assertThat(AiProviderOptions.encodingFormats(EmbeddingOptions.builder().model("model").build())).isEmpty();
            assertThat(AiProviderOptions.temperature(transcriptionOptions)).isNull();
        }

        @Test
        void shouldReadNothingWithoutOptions() {
            assertThat(AiProviderOptions.seed(null)).isNull();
            assertThat(AiProviderOptions.choiceCount(null)).isNull();
            assertThat(AiProviderOptions.requestsJsonOutput(null)).isFalse();
            assertThat(AiProviderOptions.requestsSpeechOutput(null)).isFalse();
            assertThat(AiProviderOptions.encodingFormats(null)).isEmpty();
            assertThat(AiProviderOptions.temperature(null)).isNull();
        }

    }

    @Nested
    class OpenAi {

        @Test
        void shouldReadChatCompletionsOptions() {
            OpenAiChatOptions options = OpenAiChatOptions.builder()
                    .seed(42)
                    .n(3)
                    .responseFormat(responseFormat(OpenAiChatModel.ResponseFormat.Type.JSON_OBJECT))
                    .build();

            assertThat(AiProviderOptions.seed(options)).isEqualTo(42);
            assertThat(AiProviderOptions.choiceCount(options)).isEqualTo(3);
            assertThat(AiProviderOptions.requestsJsonOutput(options)).isTrue();
            assertThat(AiProviderOptions.requestsSpeechOutput(options)).isFalse();
        }

        @Test
        void shouldReadSpeechOutput() {
            OpenAiChatOptions options = OpenAiChatOptions.builder().outputModalities(List.of("text", "audio")).build();

            assertThat(AiProviderOptions.requestsSpeechOutput(options)).isTrue();
        }

        @Test
        void shouldNotReadJsonOutputForTextResponseFormat() {
            OpenAiChatOptions options = OpenAiChatOptions.builder()
                    .responseFormat(responseFormat(OpenAiChatModel.ResponseFormat.Type.TEXT))
                    .build();

            assertThat(AiProviderOptions.requestsJsonOutput(options)).isFalse();
        }

        @Test
        void shouldReadResponsesOptions() {
            OpenAiResponsesChatOptions options = OpenAiResponsesChatOptions.builder()
                    .responseFormat(responseFormat(OpenAiChatModel.ResponseFormat.Type.JSON_OBJECT))
                    .build();

            assertThat(AiProviderOptions.requestsJsonOutput(options)).isTrue();
        }

        @Test
        void shouldReadEmbeddingOptions() {
            OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
                    .encodingFormat(OpenAiEmbeddingOptions.EncodingFormat.BASE64)
                    .build();

            assertThat(AiProviderOptions.encodingFormats(options)).containsExactly("base64");
        }

        @Test
        void shouldReadTranscriptionTemperatureWithItsDecimalValue() {
            OpenAiAudioTranscriptionOptions options = OpenAiAudioTranscriptionOptions.builder().temperature(0.2f).build();

            assertThat(AiProviderOptions.temperature(options)).isEqualTo(0.2);
        }

        private static OpenAiChatModel.ResponseFormat responseFormat(OpenAiChatModel.ResponseFormat.Type type) {
            return OpenAiChatModel.ResponseFormat.builder().type(type).build();
        }

    }

    @Nested
    class MistralAi {

        @Test
        void shouldReadChatOptions() {
            MistralAiChatOptions options = MistralAiChatOptions.builder()
                    .randomSeed(7)
                    .n(2)
                    .responseFormat(ResponseFormat.jsonObject())
                    .build();

            assertThat(AiProviderOptions.seed(options)).isEqualTo(7);
            assertThat(AiProviderOptions.choiceCount(options)).isEqualTo(2);
            assertThat(AiProviderOptions.requestsJsonOutput(options)).isTrue();
        }

        @Test
        void shouldReadEmbeddingOptions() {
            MistralAiEmbeddingOptions options = MistralAiEmbeddingOptions.builder().encodingFormat("base64").build();

            assertThat(AiProviderOptions.encodingFormats(options)).containsExactly("base64");
        }

    }

    @Nested
    class Ollama {

        @Test
        void shouldReadChatOptions() {
            OllamaChatOptions options = OllamaChatOptions.builder().seed(5).build();

            assertThat(AiProviderOptions.seed(options)).isEqualTo(5);
            assertThat(AiProviderOptions.choiceCount(options)).isNull();
        }

    }

    @Nested
    class GoogleGenAi {

        @Test
        void shouldReadChatOptions() {
            GoogleGenAiChatOptions options = GoogleGenAiChatOptions.builder()
                    .candidateCount(2)
                    .responseMimeType("application/json")
                    .build();

            assertThat(AiProviderOptions.seed(options)).isNull();
            assertThat(AiProviderOptions.choiceCount(options)).isEqualTo(2);
            assertThat(AiProviderOptions.requestsJsonOutput(options)).isTrue();
        }

        @Test
        void shouldNotReadJsonOutputForPlainText() {
            GoogleGenAiChatOptions options = GoogleGenAiChatOptions.builder().responseMimeType("text/plain").build();

            assertThat(AiProviderOptions.requestsJsonOutput(options)).isFalse();
        }

    }

}
