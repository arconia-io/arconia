package io.arconia.observation.ai.provider;

import com.google.genai.types.GenerateContentResponseUsageMetadata;
import com.openai.core.JsonMissing;
import com.openai.core.JsonValue;
import com.openai.models.audio.transcriptions.Transcription;
import com.openai.models.completions.CompletionUsage;
import com.openai.models.decisions.Decision;
import com.openai.models.responses.ResponseUsage;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.ai.audio.transcription.AudioTranscriptionResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.google.genai.metadata.GoogleGenAiUsage;
import org.springframework.ai.openai.metadata.OpenAiAudioTranscriptionResponseMetadata;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link AiProviderUsage}.
 */
class AiProviderUsageTests {

    @Nested
    class GenericUsage {

        @Test
        void shouldReadNothingMoreFromGenericUsage() {
            Usage usage = new DefaultUsage(10, 20, 30);

            assertThat(AiProviderUsage.reasoningOutputTokens(usage)).isNull();
            assertThat(AiProviderUsage.outputTokens(usage)).isEqualTo(20);
        }

        @Test
        void shouldReadNothingWithoutUsage() {
            assertThat(AiProviderUsage.reasoningOutputTokens(null)).isNull();
            assertThat(AiProviderUsage.outputTokens(null)).isNull();
            assertThat(AiProviderUsage.transcriptionUsage(null)).isInstanceOf(EmptyUsage.class);
        }

        @Test
        void shouldUseGenericTranscriptionUsageWhenReported() {
            AudioTranscriptionResponseMetadata metadata = new AudioTranscriptionResponseMetadata();
            Usage usage = new DefaultUsage(10, 20, 30);
            metadata.setUsage(usage);

            assertThat(AiProviderUsage.transcriptionUsage(metadata)).isSameAs(usage);
        }

        @Test
        void shouldFallBackToEmptyTranscriptionUsage() {
            assertThat(AiProviderUsage.transcriptionUsage(new AudioTranscriptionResponseMetadata()))
                    .isInstanceOf(EmptyUsage.class);
        }

    }

    @Nested
    class OpenAi {

        @Test
        void shouldReadReasoningTokensOfChatCompletions() {
            CompletionUsage nativeUsage = CompletionUsage.builder()
                    .promptTokens(10)
                    .completionTokens(50)
                    .totalTokens(60)
                    .completionTokensDetails(CompletionUsage.CompletionTokensDetails.builder().reasoningTokens(32).build())
                    .build();
            Usage usage = new DefaultUsage(10, 50, 60, nativeUsage);

            assertThat(AiProviderUsage.reasoningOutputTokens(usage)).isEqualTo(32L);
            assertThat(AiProviderUsage.outputTokens(usage)).isEqualTo(50);
        }

        @Test
        void shouldNotReadZeroReasoningTokens() {
            CompletionUsage nativeUsage = CompletionUsage.builder()
                    .promptTokens(10)
                    .completionTokens(50)
                    .totalTokens(60)
                    .completionTokensDetails(CompletionUsage.CompletionTokensDetails.builder().reasoningTokens(0).build())
                    .build();

            assertThat(AiProviderUsage.reasoningOutputTokens(new DefaultUsage(10, 50, 60, nativeUsage))).isNull();
        }

        @Test
        void shouldReadReasoningTokensOfResponses() {
            ResponseUsage nativeUsage = ResponseUsage.builder()
                    .inputTokens(10)
                    .inputTokensDetails(ResponseUsage.InputTokensDetails.builder().cachedTokens(0).cacheWriteTokens(0).build())
                    .outputTokens(50)
                    .outputTokensDetails(ResponseUsage.OutputTokensDetails.builder().reasoningTokens(32).build())
                    .totalTokens(60)
                    .build();

            assertThat(AiProviderUsage.reasoningOutputTokens(new DefaultUsage(10, 50, 60, nativeUsage))).isEqualTo(32L);
        }

        @Test
        void shouldIgnoreMissingReasoningDetailsOfResponses() {
            ResponseUsage nativeUsage = ResponseUsage.builder()
                    .inputTokens(10)
                    .inputTokensDetails(ResponseUsage.InputTokensDetails.builder().cachedTokens(0).cacheWriteTokens(0).build())
                    .outputTokens(50)
                    .outputTokensDetails(JsonMissing.of())
                    .totalTokens(60)
                    .build();

            assertThat(AiProviderUsage.reasoningOutputTokens(new DefaultUsage(10, 50, 60, nativeUsage))).isNull();
        }

        @Test
        void shouldReadReasoningTokensOfDecisions() {
            Decision.Usage nativeUsage = Decision.Usage.builder()
                    .inputTokens(10)
                    .inputTokensDetails(Decision.Usage.InputTokensDetails.builder().cachedTokens(0).cacheWriteTokens(0).build())
                    .outputTokens(5)
                    .outputTokensDetails(Decision.Usage.OutputTokensDetails.builder().reasoningTokens(3).build())
                    .totalTokens(15)
                    .build();

            assertThat(AiProviderUsage.reasoningOutputTokens(new DefaultUsage(10, 5, 15, nativeUsage))).isEqualTo(3L);
        }

        @Test
        void shouldReadTranscriptionUsageInTokens() {
            Transcription.Usage nativeUsage = Transcription.Usage.ofTokens(Transcription.Usage.Tokens.builder()
                    .inputTokens(120)
                    .outputTokens(30)
                    .totalTokens(150)
                    .build());
            var metadata = new OpenAiAudioTranscriptionResponseMetadata(null, null, nativeUsage, null, null);

            Usage usage = AiProviderUsage.transcriptionUsage(metadata);

            assertThat(usage.getPromptTokens()).isEqualTo(120);
            assertThat(usage.getCompletionTokens()).isEqualTo(30);
            assertThat(usage.getTotalTokens()).isEqualTo(150);
            assertThat(usage.getNativeUsage()).isSameAs(nativeUsage);
        }

        @Test
        void shouldNotReadTranscriptionUsageWithMissingTokenCounts() {
            Transcription.Usage nativeUsage = Transcription.Usage.ofTokens(Transcription.Usage.Tokens.builder()
                    .inputTokens(JsonMissing.of())
                    .outputTokens(30)
                    .totalTokens(150)
                    .build());
            var metadata = new OpenAiAudioTranscriptionResponseMetadata(null, null, nativeUsage, null, null);

            assertThat(AiProviderUsage.transcriptionUsage(metadata)).isInstanceOf(EmptyUsage.class);
        }

        @Test
        void shouldNotReadTranscriptionUsageWithTokenCountsOfUnexpectedType() {
            Transcription.Usage nativeUsage = Transcription.Usage.ofTokens(Transcription.Usage.Tokens.builder()
                    .inputTokens(JsonValue.from("many"))
                    .outputTokens(30)
                    .totalTokens(150)
                    .build());
            var metadata = new OpenAiAudioTranscriptionResponseMetadata(null, null, nativeUsage, null, null);

            assertThat(AiProviderUsage.transcriptionUsage(metadata)).isInstanceOf(EmptyUsage.class);
        }

        @Test
        void shouldNotReadTranscriptionUsageInSeconds() {
            Transcription.Usage nativeUsage = Transcription.Usage.ofDuration(
                    Transcription.Usage.Duration.builder().seconds(3.5).build());
            var metadata = new OpenAiAudioTranscriptionResponseMetadata(null, null, nativeUsage, null, null);

            assertThat(AiProviderUsage.transcriptionUsage(metadata)).isInstanceOf(EmptyUsage.class);
        }

    }

    @Nested
    class GoogleGenAi {

        @Test
        void shouldReadThoughtsTokensAndAddThemToOutputTokens() {
            Usage usage = GoogleGenAiUsage.from(GenerateContentResponseUsageMetadata.builder()
                    .promptTokenCount(10)
                    .candidatesTokenCount(20)
                    .thoughtsTokenCount(15)
                    .totalTokenCount(45)
                    .build());

            assertThat(AiProviderUsage.reasoningOutputTokens(usage)).isEqualTo(15L);
            assertThat(AiProviderUsage.outputTokens(usage)).isEqualTo(35);
        }

        @Test
        void shouldKeepOutputTokensWithoutThoughts() {
            Usage usage = GoogleGenAiUsage.from(GenerateContentResponseUsageMetadata.builder()
                    .promptTokenCount(10)
                    .candidatesTokenCount(20)
                    .totalTokenCount(30)
                    .build());

            assertThat(AiProviderUsage.reasoningOutputTokens(usage)).isNull();
            assertThat(AiProviderUsage.outputTokens(usage)).isEqualTo(20);
        }

    }

}
