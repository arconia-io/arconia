package io.arconia.observation.opentelemetry.ai.langsmith;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.tracing.handler.TracingObservationHandler;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.audio.transcription.observation.TranscriptionModelObservationContext;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelObservationContext;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.decision.observation.DecisionModelObservationContext;
import org.springframework.ai.embedding.observation.EmbeddingModelObservationContext;
import org.springframework.ai.image.observation.ImageModelObservationContext;

import io.arconia.core.annotations.Internal;
import io.arconia.observation.ai.provider.AiProviderUsage;
import io.arconia.observation.opentelemetry.ai.shared.GenAiUsage;
import io.arconia.observation.opentelemetry.ai.shared.MicrometerBridge;

/**
 * Observation handler recording the token usage of model calls (chat, embedding, image, decision, text-to-speech,
 * and transcription) as numeric span attributes, since LangSmith expects numbers and Micrometer key values are always
 * strings.
 */
@Internal
public final class LangSmithTokenUsageObservationHandler implements ObservationHandler<Observation.Context> {

    @Override
    public void onStop(Observation.Context context) {
        Usage usage = usage(context);
        if (GenAiUsage.isUnreported(usage)) {
            return;
        }
        Span span = MicrometerBridge.extractOtelSpan(context.get(TracingObservationHandler.TracingContext.class));
        if (span == null) {
            return;
        }
        setTokens(span, GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS, usage.getPromptTokens());
        setTokens(span, LangSmithAttributes.GEN_AI_USAGE_TOTAL_TOKENS, usage.getTotalTokens());
        if (!(context instanceof EmbeddingModelObservationContext)) {
            setTokens(span, GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS, AiProviderUsage.outputTokens(usage));
        }
        Long reasoningTokens = AiProviderUsage.reasoningOutputTokens(usage);
        if (reasoningTokens != null) {
            span.setAttribute(GenAiIncubatingAttributes.GEN_AI_USAGE_REASONING_OUTPUT_TOKENS, reasoningTokens);
        }
        if (context instanceof ChatModelObservationContext) {
            if (usage.getCacheReadInputTokens() != null) {
                span.setAttribute(GenAiIncubatingAttributes.GEN_AI_USAGE_CACHE_READ_INPUT_TOKENS, usage.getCacheReadInputTokens());
            }
            if (usage.getCacheWriteInputTokens() != null) {
                span.setAttribute(LangSmithAttributes.GEN_AI_USAGE_CACHE_WRITE_INPUT_TOKENS, usage.getCacheWriteInputTokens());
            }
        }
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof ChatModelObservationContext || context instanceof EmbeddingModelObservationContext
                || context instanceof DecisionModelObservationContext || context instanceof TextToSpeechModelObservationContext
                || context instanceof TranscriptionModelObservationContext || context instanceof ImageModelObservationContext;
    }

    private static @Nullable Usage usage(Observation.Context context) {
        if (context instanceof ChatModelObservationContext chatContext && chatContext.getResponse() != null) {
            return chatContext.getResponse().getMetadata().getUsage();
        }
        if (context instanceof EmbeddingModelObservationContext embeddingContext && embeddingContext.getResponse() != null) {
            return embeddingContext.getResponse().getMetadata().getUsage();
        }
        if (context instanceof DecisionModelObservationContext decisionContext && decisionContext.getResponse() != null) {
            return decisionContext.getResponse().getMetadata().getUsage();
        }
        if (context instanceof TextToSpeechModelObservationContext speechContext && speechContext.getResponse() != null) {
            return speechContext.getResponse().getMetadata().getUsage();
        }
        if (context instanceof TranscriptionModelObservationContext transcriptionContext && transcriptionContext.getResponse() != null) {
            return AiProviderUsage.transcriptionUsage(transcriptionContext.getResponse().getMetadata());
        }
        if (context instanceof ImageModelObservationContext imageContext && imageContext.getResponse() != null) {
            return imageContext.getResponse().getMetadata().getUsage();
        }
        return null;
    }

    private static void setTokens(Span span, AttributeKey<Long> key, @Nullable Integer tokens) {
        if (tokens != null) {
            span.setAttribute(key, tokens.longValue());
        }
    }

}
