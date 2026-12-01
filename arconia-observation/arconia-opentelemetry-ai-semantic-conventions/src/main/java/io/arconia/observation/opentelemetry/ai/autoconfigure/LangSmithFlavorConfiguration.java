package io.arconia.observation.opentelemetry.ai.autoconfigure;

import java.util.List;

import org.springframework.ai.audio.transcription.observation.TranscriptionModelObservationConvention;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelObservationConvention;
import org.springframework.ai.chat.client.advisor.observation.AdvisorObservationConvention;
import org.springframework.ai.chat.client.observation.ChatClientObservationConvention;
import org.springframework.ai.chat.observation.ChatModelObservationConvention;
import org.springframework.ai.decision.observation.DecisionModelObservationConvention;
import org.springframework.ai.embedding.observation.EmbeddingModelObservationConvention;
import org.springframework.ai.image.observation.ImageModelObservationConvention;
import org.springframework.ai.tool.observation.ToolCallingObservationConvention;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.arconia.observation.opentelemetry.ai.langsmith.LangSmithAdvisorObservationConvention;
import io.arconia.observation.opentelemetry.ai.langsmith.LangSmithAttributes;
import io.arconia.observation.opentelemetry.ai.langsmith.LangSmithChatClientObservationConvention;
import io.arconia.observation.opentelemetry.ai.langsmith.LangSmithChatModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.langsmith.LangSmithDecisionModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.langsmith.LangSmithEmbeddingModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.langsmith.LangSmithImageModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.langsmith.LangSmithTextToSpeechModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.langsmith.LangSmithTokenUsageObservationHandler;
import io.arconia.observation.opentelemetry.ai.langsmith.LangSmithToolCallingObservationConvention;
import io.arconia.observation.opentelemetry.ai.langsmith.LangSmithTranscriptionModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConversationIdObservationHandler;

/**
 * Conventions of the {@code langsmith} flavor, on top of the shared OpenTelemetry GenAI ones.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = OpenTelemetryAiConventionsProperties.CONFIG_PREFIX, name = "flavor", havingValue = "langsmith")
class LangSmithFlavorConfiguration {

    @Bean
    @ConditionalOnMissingBean(ChatModelObservationConvention.class)
    LangSmithChatModelObservationConvention chatModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        return new LangSmithChatModelObservationConvention(properties);
    }

    @Bean
    @ConditionalOnMissingBean(EmbeddingModelObservationConvention.class)
    LangSmithEmbeddingModelObservationConvention embeddingModelObservationConvention() {
        return new LangSmithEmbeddingModelObservationConvention();
    }

    @Bean
    @ConditionalOnMissingBean(ToolCallingObservationConvention.class)
    LangSmithToolCallingObservationConvention toolCallingObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        return new LangSmithToolCallingObservationConvention(properties);
    }

    @Bean
    @ConditionalOnMissingBean(ImageModelObservationConvention.class)
    LangSmithImageModelObservationConvention imageModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        return new LangSmithImageModelObservationConvention(properties);
    }

    @Bean
    @ConditionalOnMissingBean(DecisionModelObservationConvention.class)
    LangSmithDecisionModelObservationConvention decisionModelObservationConvention() {
        return new LangSmithDecisionModelObservationConvention();
    }

    @Bean
    @ConditionalOnMissingBean(TextToSpeechModelObservationConvention.class)
    LangSmithTextToSpeechModelObservationConvention textToSpeechModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        return new LangSmithTextToSpeechModelObservationConvention(properties);
    }

    @Bean
    @ConditionalOnMissingBean(TranscriptionModelObservationConvention.class)
    LangSmithTranscriptionModelObservationConvention transcriptionModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        return new LangSmithTranscriptionModelObservationConvention(properties);
    }

    @Bean
    @ConditionalOnMissingBean(LangSmithTokenUsageObservationHandler.class)
    @ConditionalOnClass(name = "io.micrometer.tracing.otel.bridge.OtelSpan")
    LangSmithTokenUsageObservationHandler tokenUsageObservationHandler() {
        return new LangSmithTokenUsageObservationHandler();
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({ ChatClientObservationConvention.class, AdvisorObservationConvention.class })
    static class ChatClientConventionsConfiguration {

        @Bean
        @ConditionalOnMissingBean(ChatClientObservationConvention.class)
        LangSmithChatClientObservationConvention chatClientObservationConvention(OpenTelemetryAiConventionsProperties properties) {
            return new LangSmithChatClientObservationConvention(properties);
        }

        @Bean
        @ConditionalOnMissingBean(AdvisorObservationConvention.class)
        LangSmithAdvisorObservationConvention advisorObservationConvention() {
            return new LangSmithAdvisorObservationConvention();
        }

        @Bean
        @ConditionalOnMissingBean(GenAiConversationIdObservationHandler.class)
        GenAiConversationIdObservationHandler conversationIdObservationHandler() {
            return new GenAiConversationIdObservationHandler(List.of(LangSmithAttributes.LANGSMITH_METADATA_THREAD_ID));
        }

    }

}
