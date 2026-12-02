package io.arconia.observation.opentelemetry.ai.langsmith;

import java.util.List;

import com.openai.models.audio.transcriptions.Transcription;
import com.openai.models.completions.CompletionUsage;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationConvention;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import io.micrometer.tracing.handler.DefaultTracingObservationHandler;
import io.micrometer.tracing.handler.TracingObservationHandler;
import io.micrometer.tracing.otel.bridge.OtelCurrentTraceContext;
import io.micrometer.tracing.otel.bridge.OtelSpan;
import io.micrometer.tracing.otel.bridge.OtelTracer;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.sdk.testing.exporter.InMemorySpanExporter;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.ai.audio.transcription.AudioTranscription;
import org.springframework.ai.audio.transcription.AudioTranscriptionPrompt;
import org.springframework.ai.audio.transcription.AudioTranscriptionResponse;
import org.springframework.ai.audio.transcription.AudioTranscriptionResponseMetadata;
import org.springframework.ai.audio.transcription.observation.TranscriptionModelObservationContext;
import org.springframework.ai.audio.tts.Speech;
import org.springframework.ai.audio.tts.TextToSpeechPrompt;
import org.springframework.ai.audio.tts.TextToSpeechResponse;
import org.springframework.ai.audio.tts.TextToSpeechResponseMetadata;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelObservationContext;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.decision.DecisionPrompt;
import org.springframework.ai.decision.DecisionResponse;
import org.springframework.ai.decision.DecisionResponseMetadata;
import org.springframework.ai.decision.answer.YesNoAnswer;
import org.springframework.ai.decision.observation.DecisionModelObservationContext;
import org.springframework.ai.decision.question.YesNoQuestion;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingOptions;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.embedding.EmbeddingResponseMetadata;
import org.springframework.ai.embedding.observation.EmbeddingModelObservationContext;
import org.springframework.ai.image.Image;
import org.springframework.ai.image.ImageGeneration;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import org.springframework.ai.image.ImageResponseMetadata;
import org.springframework.ai.image.observation.ImageModelObservationContext;
import org.springframework.ai.observation.conventions.AiProvider;
import org.springframework.ai.openai.metadata.OpenAiAudioTranscriptionResponseMetadata;
import org.springframework.core.io.ByteArrayResource;

import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link LangSmithTokenUsageObservationHandler}.
 */
class LangSmithTokenUsageObservationHandlerTests {

    private final InMemorySpanExporter spanExporter = InMemorySpanExporter.create();

    private final SdkTracerProvider tracerProvider = SdkTracerProvider.builder()
            .addSpanProcessor(SimpleSpanProcessor.create(spanExporter))
            .build();

    private final LangSmithTokenUsageObservationHandler handler = new LangSmithTokenUsageObservationHandler();

    @AfterEach
    void tearDown() {
        tracerProvider.close();
    }

    @Nested
    class ChatModel {

        @Test
        void shouldSetTokenUsageAsNumbers() {
            SpanData span = observe(chatContext(new DefaultUsage(100, 20, 120, null, 80L, 10L)));

            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS)).isEqualTo(100L);
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS)).isEqualTo(20L);
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS)).isEqualTo(120L);
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_CACHE_READ_INPUT_TOKENS)).isEqualTo(80L);
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_CACHE_WRITE_INPUT_TOKENS)).isEqualTo(10L);
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_CACHE_CREATION_INPUT_TOKENS)).isNull();
        }

        @Test
        void shouldSetReasoningTokensAsNumbers() {
            SpanData span = observe(chatContext(new DefaultUsage(10, 50, 60, CompletionUsage.builder()
                    .promptTokens(10)
                    .completionTokens(50)
                    .totalTokens(60)
                    .completionTokensDetails(CompletionUsage.CompletionTokensDetails.builder().reasoningTokens(32).build())
                    .build())));

            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS)).isEqualTo(50L);
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_REASONING_OUTPUT_TOKENS)).isEqualTo(32L);
        }

        @Test
        void shouldNotSetCacheTokensWhenNotReported() {
            SpanData span = observe(chatContext(new DefaultUsage(100, 20, 120)));

            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS)).isEqualTo(100L);
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_CACHE_READ_INPUT_TOKENS)).isNull();
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_CACHE_WRITE_INPUT_TOKENS)).isNull();
        }

        @Test
        void shouldNotSetTokenUsageWhenNotReported() {
            SpanData span = observe(chatContext(new EmptyUsage()));

            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS)).isNull();
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS)).isNull();
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS)).isNull();
        }

        @Test
        void shouldNotSetTokenUsageWithoutResponse() {
            ChatModelObservationContext context = ChatModelObservationContext.builder()
                    .prompt(new Prompt(List.of(new UserMessage("Hi"))))
                    .provider(AiProvider.SPRING_AI.value())
                    .build();

            assertThat(observe(context).getAttributes().isEmpty()).isTrue();
        }

        private static ChatModelObservationContext chatContext(Usage usage) {
            ChatModelObservationContext context = ChatModelObservationContext.builder()
                    .prompt(new Prompt(List.of(new UserMessage("Hi"))))
                    .provider(AiProvider.SPRING_AI.value())
                    .build();
            context.setResponse(ChatResponse.builder()
                    .metadata(ChatResponseMetadata.builder().id("resp-1").model("gpt-5").usage(usage).build())
                    .generations(List.of(new Generation(AssistantMessage.builder().content("Hello").build())))
                    .build());
            return context;
        }

    }

    @Nested
    class EmbeddingModel {

        @Test
        void shouldSetTokenUsageAsNumbers() {
            SpanData span = observe(embeddingContext(new DefaultUsage(100, 0, 100)));

            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS)).isEqualTo(100L);
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS)).isEqualTo(100L);
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS)).isNull();
        }

        @Test
        void shouldNotSetTokenUsageWhenNotReported() {
            SpanData span = observe(embeddingContext(new EmptyUsage()));

            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS)).isNull();
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS)).isNull();
        }

        @Test
        void shouldNotSetTokenUsageWithoutResponse() {
            EmbeddingModelObservationContext context = EmbeddingModelObservationContext.builder()
                    .embeddingRequest(new EmbeddingRequest(List.of("Hi"), EmbeddingOptions.builder().build()))
                    .provider(AiProvider.SPRING_AI.value())
                    .build();

            assertThat(observe(context).getAttributes().isEmpty()).isTrue();
        }

        private static EmbeddingModelObservationContext embeddingContext(Usage usage) {
            EmbeddingModelObservationContext context = EmbeddingModelObservationContext.builder()
                    .embeddingRequest(new EmbeddingRequest(List.of("Hi"), EmbeddingOptions.builder().build()))
                    .provider(AiProvider.SPRING_AI.value())
                    .build();
            context.setResponse(new EmbeddingResponse(List.of(new Embedding(new float[] {0.1f, 0.2f}, 0)),
                    new EmbeddingResponseMetadata("text-embedding-3", usage)));
            return context;
        }

    }

    @Nested
    class DecisionModel {

        @Test
        void shouldSetTokenUsageAsNumbers() {
            SpanData span = observe(decisionContext(new DefaultUsage(50, 1, 51)));

            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS)).isEqualTo(50L);
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS)).isEqualTo(1L);
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS)).isEqualTo(51L);
        }

        @Test
        void shouldNotSetTokenUsageWhenNotReported() {
            SpanData span = observe(decisionContext(new EmptyUsage()));

            assertThat(span.getAttributes().isEmpty()).isTrue();
        }

        private static DecisionModelObservationContext decisionContext(Usage usage) {
            DecisionPrompt prompt = DecisionPrompt.builder()
                    .text("Win a free cruise, click here!")
                    .question("spam", YesNoQuestion.of("Is this message spam?"))
                    .build();
            DecisionModelObservationContext context = DecisionModelObservationContext.builder()
                    .decisionPrompt(prompt)
                    .provider(AiProvider.OPENAI.value())
                    .build();
            context.setResponse(DecisionResponse.builder(prompt)
                    .answer("spam", YesNoAnswer.builder().probability(0.97).build())
                    .metadata(DecisionResponseMetadata.builder().usage(usage).build())
                    .build());
            return context;
        }

    }

    @Nested
    class TranscriptionModel {

        @Test
        void shouldSetTokenUsageAsNumbers() {
            TranscriptionModelObservationContext context = TranscriptionModelObservationContext.builder()
                    .prompt(new AudioTranscriptionPrompt(new ByteArrayResource(new byte[] { 1, 2, 3 })))
                    .provider(AiProvider.OPENAI.value())
                    .build();
            AudioTranscriptionResponseMetadata metadata = new AudioTranscriptionResponseMetadata();
            metadata.setUsage(new DefaultUsage(30, 12, 42));
            context.setResponse(new AudioTranscriptionResponse(new AudioTranscription("Hello"), metadata));

            SpanData span = observe(context);

            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS)).isEqualTo(30L);
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS)).isEqualTo(12L);
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS)).isEqualTo(42L);
        }

        @Test
        void shouldSetTokenUsageFromProviderMetadataAsNumbers() {
            TranscriptionModelObservationContext context = TranscriptionModelObservationContext.builder()
                    .prompt(new AudioTranscriptionPrompt(new ByteArrayResource(new byte[] { 1, 2, 3 })))
                    .provider(AiProvider.OPENAI.value())
                    .build();
            Transcription.Usage nativeUsage = Transcription.Usage.ofTokens(Transcription.Usage.Tokens.builder()
                    .inputTokens(120)
                    .outputTokens(30)
                    .totalTokens(150)
                    .build());
            context.setResponse(new AudioTranscriptionResponse(new AudioTranscription("Hello"),
                    new OpenAiAudioTranscriptionResponseMetadata(null, null, nativeUsage, null, null)));

            SpanData span = observe(context);

            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS)).isEqualTo(120L);
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS)).isEqualTo(30L);
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS)).isEqualTo(150L);
        }

    }

    @Nested
    class ImageModel {

        @Test
        void shouldSetTokenUsageAsNumbers() {
            ImageModelObservationContext context = ImageModelObservationContext.builder()
                    .imagePrompt(new ImagePrompt("A sunset over the ocean"))
                    .provider(AiProvider.OPENAI.value())
                    .build();
            ImageResponseMetadata metadata = new ImageResponseMetadata();
            metadata.setUsage(new DefaultUsage(20, 4000, 4020));
            context.setResponse(new ImageResponse(List.of(new ImageGeneration(new Image("https://example.com/sunset.png", null))), metadata));

            SpanData span = observe(context);

            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS)).isEqualTo(20L);
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS)).isEqualTo(4000L);
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS)).isEqualTo(4020L);
        }

    }

    /**
     * Runs each LangSmith convention with the tracing handler and the token handler registered as Spring Boot does:
     * the tracing handler first, so that the token handler stops before it and the span attributes written from the
     * key values come last. The token counts must still be numbers, since the conventions leave them out of the key
     * values.
     */
    @Nested
    class WithConventionsAndTracing {

        private final OpenTelemetryAiConventionsProperties properties = new OpenTelemetryAiConventionsProperties();

        @Test
        void keepsChatTokenUsageAsNumbers() {
            SpanData span = observeWithTracing(new LangSmithChatModelObservationConvention(properties),
                    ChatModel.chatContext(new DefaultUsage(100, 20, 120)));

            assertNumericTokenUsage(span, 100L, 20L, 120L);
        }

        @Test
        void keepsEmbeddingTokenUsageAsNumbers() {
            SpanData span = observeWithTracing(new LangSmithEmbeddingModelObservationConvention(),
                    EmbeddingModel.embeddingContext(new DefaultUsage(100, 0, 100)));

            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS)).isEqualTo(100L);
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS)).isEqualTo(100L);
        }

        @Test
        void keepsDecisionTokenUsageAsNumbers() {
            SpanData span = observeWithTracing(new LangSmithDecisionModelObservationConvention(),
                    DecisionModel.decisionContext(new DefaultUsage(50, 1, 51)));

            assertNumericTokenUsage(span, 50L, 1L, 51L);
        }

        @Test
        void keepsTranscriptionTokenUsageAsNumbers() {
            TranscriptionModelObservationContext context = TranscriptionModelObservationContext.builder()
                    .prompt(new AudioTranscriptionPrompt(new ByteArrayResource(new byte[] { 1, 2, 3 })))
                    .provider(AiProvider.OPENAI.value())
                    .build();
            AudioTranscriptionResponseMetadata metadata = new AudioTranscriptionResponseMetadata();
            metadata.setUsage(new DefaultUsage(30, 12, 42));
            context.setResponse(new AudioTranscriptionResponse(new AudioTranscription("Hello"), metadata));

            SpanData span = observeWithTracing(new LangSmithTranscriptionModelObservationConvention(properties), context);

            assertNumericTokenUsage(span, 30L, 12L, 42L);
        }

        @Test
        void keepsImageTokenUsageAsNumbers() {
            ImageModelObservationContext context = ImageModelObservationContext.builder()
                    .imagePrompt(new ImagePrompt("A sunset over the ocean"))
                    .provider(AiProvider.OPENAI.value())
                    .build();
            ImageResponseMetadata metadata = new ImageResponseMetadata();
            metadata.setUsage(new DefaultUsage(20, 4000, 4020));
            context.setResponse(new ImageResponse(List.of(new ImageGeneration(new Image("https://example.com/sunset.png", null))), metadata));

            SpanData span = observeWithTracing(new LangSmithImageModelObservationConvention(properties), context);

            assertNumericTokenUsage(span, 20L, 4000L, 4020L);
        }

        @Test
        void keepsTextToSpeechTokenUsageAsNumbers() {
            TextToSpeechModelObservationContext context = TextToSpeechModelObservationContext.builder()
                    .prompt(new TextToSpeechPrompt("Welcome to Arconia"))
                    .provider(AiProvider.OPENAI.value())
                    .build();
            TextToSpeechResponseMetadata metadata = new TextToSpeechResponseMetadata();
            metadata.setUsage(new DefaultUsage(30, 120, 150));
            context.setResponse(new TextToSpeechResponse(List.of(new Speech(new byte[] { 1, 2, 3 })), metadata));

            SpanData span = observeWithTracing(new LangSmithTextToSpeechModelObservationConvention(properties), context);

            assertNumericTokenUsage(span, 30L, 120L, 150L);
        }

        private <C extends Observation.Context> SpanData observeWithTracing(ObservationConvention<C> convention, C context) {
            OtelTracer tracer = new OtelTracer(tracerProvider.get("test"), new OtelCurrentTraceContext(), event -> {});
            ObservationRegistry registry = ObservationRegistry.create();
            registry.observationConfig()
                    .observationHandler(new ObservationHandler.FirstMatchingCompositeObservationHandler(
                            new DefaultTracingObservationHandler(tracer)))
                    .observationHandler(handler);
            Observation.createNotStarted(convention, () -> context, registry).start().stop();

            assertThat(spanExporter.getFinishedSpanItems()).hasSize(1);
            return spanExporter.getFinishedSpanItems().getFirst();
        }

        private static void assertNumericTokenUsage(SpanData span, long input, long output, long total) {
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS)).isEqualTo(input);
            assertThat(span.getAttributes().get(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS)).isEqualTo(output);
            assertThat(span.getAttributes().get(LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS)).isEqualTo(total);
        }

    }

    // Helpers

    private SpanData observe(Observation.Context context) {
        Span span = tracerProvider.get("test").spanBuilder("model call").startSpan();
        TracingObservationHandler.TracingContext tracingContext = new TracingObservationHandler.TracingContext();
        tracingContext.setSpan(OtelSpan.fromOtel(span));
        context.put(TracingObservationHandler.TracingContext.class, tracingContext);

        ObservationRegistry registry = ObservationRegistry.create();
        registry.observationConfig().observationHandler(handler);
        Observation.createNotStarted("gen_ai.client.operation.duration", () -> context, registry).start().stop();
        span.end();

        assertThat(spanExporter.getFinishedSpanItems()).hasSize(1);
        return spanExporter.getFinishedSpanItems().getFirst();
    }

}
