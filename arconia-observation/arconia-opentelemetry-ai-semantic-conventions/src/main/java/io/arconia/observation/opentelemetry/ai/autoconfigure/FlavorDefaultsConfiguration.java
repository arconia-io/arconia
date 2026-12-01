package io.arconia.observation.opentelemetry.ai.autoconfigure;

import io.micrometer.core.instrument.MeterRegistry;

import org.springframework.ai.audio.transcription.observation.TranscriptionModelMeterObservationHandler;
import org.springframework.ai.audio.transcription.observation.TranscriptionModelObservationConvention;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelMeterObservationHandler;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelObservationConvention;
import org.springframework.ai.chat.client.advisor.observation.AdvisorObservationConvention;
import org.springframework.ai.chat.client.observation.ChatClientObservationConvention;
import org.springframework.ai.chat.observation.ChatModelMeterObservationHandler;
import org.springframework.ai.decision.observation.DecisionModelMeterObservationHandler;
import org.springframework.ai.decision.observation.DecisionModelObservationConvention;
import org.springframework.ai.embedding.observation.EmbeddingModelMeterObservationHandler;
import org.springframework.ai.embedding.observation.EmbeddingModelObservationConvention;
import org.springframework.ai.image.observation.ImageModelMeterObservationHandler;
import org.springframework.ai.image.observation.ImageModelObservationConvention;
import org.springframework.ai.tool.observation.ToolCallingObservationConvention;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryAdvisorObservationConvention;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryChatModelMeterObservationHandler;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryDecisionModelMeterObservationHandler;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryDecisionModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryEmbeddingMeterObservationHandler;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryEmbeddingModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryImageModelMeterObservationHandler;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryImageModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryTextToSpeechModelMeterObservationHandler;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryTextToSpeechModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryToolCallingObservationConvention;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryTranscriptionModelMeterObservationHandler;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryTranscriptionModelObservationConvention;

/**
 * Conventions and handlers shared by all the flavors, based on the OpenTelemetry GenAI semantic conventions.
 * It's imported after the flavor configurations, so that the conventions a flavor defines take precedence
 * over these defaults.
 */
@Configuration(proxyBeanMethods = false)
class FlavorDefaultsConfiguration {

    @Bean
    @ConditionalOnMissingBean(EmbeddingModelObservationConvention.class)
    OpenTelemetryEmbeddingModelObservationConvention embeddingModelObservationConvention() {
        return new OpenTelemetryEmbeddingModelObservationConvention();
    }

    @Bean
    @ConditionalOnMissingBean(ImageModelObservationConvention.class)
    OpenTelemetryImageModelObservationConvention imageModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        return new OpenTelemetryImageModelObservationConvention(properties);
    }

    @Bean
    @ConditionalOnMissingBean(DecisionModelObservationConvention.class)
    OpenTelemetryDecisionModelObservationConvention decisionModelObservationConvention() {
        return new OpenTelemetryDecisionModelObservationConvention();
    }

    @Bean
    @ConditionalOnMissingBean(TextToSpeechModelObservationConvention.class)
    OpenTelemetryTextToSpeechModelObservationConvention textToSpeechModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        return new OpenTelemetryTextToSpeechModelObservationConvention(properties);
    }

    @Bean
    @ConditionalOnMissingBean(TranscriptionModelObservationConvention.class)
    OpenTelemetryTranscriptionModelObservationConvention transcriptionModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        return new OpenTelemetryTranscriptionModelObservationConvention(properties);
    }

    @Bean
    @ConditionalOnMissingBean(ToolCallingObservationConvention.class)
    OpenTelemetryToolCallingObservationConvention toolCallingObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        return new OpenTelemetryToolCallingObservationConvention(properties);
    }

    @Bean
    @ConditionalOnBean(MeterRegistry.class)
    @ConditionalOnMissingBean(ChatModelMeterObservationHandler.class)
    OpenTelemetryChatModelMeterObservationHandler chatModelMeterObservationHandler(MeterRegistry meterRegistry) {
        return new OpenTelemetryChatModelMeterObservationHandler(meterRegistry);
    }

    @Bean
    @ConditionalOnBean(MeterRegistry.class)
    @ConditionalOnMissingBean(EmbeddingModelMeterObservationHandler.class)
    OpenTelemetryEmbeddingMeterObservationHandler embeddingModelMeterObservationHandler(MeterRegistry meterRegistry) {
        return new OpenTelemetryEmbeddingMeterObservationHandler(meterRegistry);
    }

    @Bean
    @ConditionalOnBean(MeterRegistry.class)
    @ConditionalOnMissingBean(ImageModelMeterObservationHandler.class)
    OpenTelemetryImageModelMeterObservationHandler imageModelMeterObservationHandler(MeterRegistry meterRegistry) {
        return new OpenTelemetryImageModelMeterObservationHandler(meterRegistry);
    }

    @Bean
    @ConditionalOnBean(MeterRegistry.class)
    @ConditionalOnMissingBean(DecisionModelMeterObservationHandler.class)
    OpenTelemetryDecisionModelMeterObservationHandler decisionModelMeterObservationHandler(MeterRegistry meterRegistry) {
        return new OpenTelemetryDecisionModelMeterObservationHandler(meterRegistry);
    }

    @Bean
    @ConditionalOnBean(MeterRegistry.class)
    @ConditionalOnMissingBean(TextToSpeechModelMeterObservationHandler.class)
    OpenTelemetryTextToSpeechModelMeterObservationHandler textToSpeechModelMeterObservationHandler(MeterRegistry meterRegistry) {
        return new OpenTelemetryTextToSpeechModelMeterObservationHandler(meterRegistry);
    }

    @Bean
    @ConditionalOnBean(MeterRegistry.class)
    @ConditionalOnMissingBean(TranscriptionModelMeterObservationHandler.class)
    OpenTelemetryTranscriptionModelMeterObservationHandler transcriptionModelMeterObservationHandler(MeterRegistry meterRegistry) {
        return new OpenTelemetryTranscriptionModelMeterObservationHandler(meterRegistry);
    }

    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass({ ChatClientObservationConvention.class, AdvisorObservationConvention.class })
    static class ChatClientConventionsConfiguration {

        @Bean
        @ConditionalOnMissingBean(AdvisorObservationConvention.class)
        OpenTelemetryAdvisorObservationConvention advisorObservationConvention() {
            return new OpenTelemetryAdvisorObservationConvention();
        }

    }

}
