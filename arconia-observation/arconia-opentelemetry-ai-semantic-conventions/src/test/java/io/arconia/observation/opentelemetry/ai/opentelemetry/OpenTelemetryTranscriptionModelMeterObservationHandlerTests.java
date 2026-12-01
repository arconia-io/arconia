package io.arconia.observation.opentelemetry.ai.opentelemetry;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.junit.jupiter.api.Test;
import org.springframework.ai.audio.transcription.observation.TranscriptionModelObservationContext;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.EmptyUsage;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryTranscriptionModelMeterObservationHandler}.
 */
class OpenTelemetryTranscriptionModelMeterObservationHandlerTests {

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    private final OpenTelemetryTranscriptionModelMeterObservationHandler handler =
            new OpenTelemetryTranscriptionModelMeterObservationHandler(meterRegistry);

    @Test
    void shouldSupportTranscriptionModelContextsOnly() {
        assertThat(handler.supportsContext(OpenTelemetryTranscriptionModelObservationConventionTests.createContext("whisper-1", false))).isTrue();
        assertThat(handler.supportsContext(new Observation.Context())).isFalse();
    }

    @Test
    void shouldRecordTokenUsageAsDistributionSummaries() {
        TranscriptionModelObservationContext context = OpenTelemetryTranscriptionModelObservationConventionTests.createContext("whisper-1", false);
        context.setResponse(OpenTelemetryTranscriptionModelObservationConventionTests.createResponse(new DefaultUsage(30, 120, 150)));

        handler.onStop(context);

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME)
                .tag(GenAiIncubatingAttributes.GEN_AI_TOKEN_TYPE.getKey(), GenAiIncubatingAttributes.GenAiTokenTypeIncubatingValues.INPUT)
                .summary()).isNotNull().satisfies(summary -> assertThat(summary.totalAmount()).isEqualTo(30));
        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME)
                .tag(GenAiIncubatingAttributes.GEN_AI_TOKEN_TYPE.getKey(), GenAiIncubatingAttributes.GenAiTokenTypeIncubatingValues.OUTPUT)
                .summary()).isNotNull().satisfies(summary -> assertThat(summary.totalAmount()).isEqualTo(120));
        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME).counters()).isEmpty();
    }

    @Test
    void shouldRecordTokenUsageFromProviderMetadata() {
        TranscriptionModelObservationContext context = OpenTelemetryTranscriptionModelObservationConventionTests.createContext("gpt-4o-transcribe", false);
        context.setResponse(OpenTelemetryTranscriptionModelObservationConventionTests.createOpenAiResponse(120, 30, 150));

        handler.onStop(context);

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME)
                .tag(GenAiIncubatingAttributes.GEN_AI_TOKEN_TYPE.getKey(), GenAiIncubatingAttributes.GenAiTokenTypeIncubatingValues.INPUT)
                .summary()).isNotNull().satisfies(summary -> assertThat(summary.totalAmount()).isEqualTo(120));
        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME)
                .tag(GenAiIncubatingAttributes.GEN_AI_TOKEN_TYPE.getKey(), GenAiIncubatingAttributes.GenAiTokenTypeIncubatingValues.OUTPUT)
                .summary()).isNotNull().satisfies(summary -> assertThat(summary.totalAmount()).isEqualTo(30));
    }

    @Test
    void shouldNotRecordTokenUsageWhenNotReported() {
        TranscriptionModelObservationContext context = OpenTelemetryTranscriptionModelObservationConventionTests.createContext("whisper-1", false);
        context.setResponse(OpenTelemetryTranscriptionModelObservationConventionTests.createResponse(new EmptyUsage()));

        handler.onStop(context);

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME).meters()).isEmpty();
    }

    @Test
    void shouldNotRecordTokenUsageWithoutResponse() {
        handler.onStop(OpenTelemetryTranscriptionModelObservationConventionTests.createContext("whisper-1", false));

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME).meters()).isEmpty();
    }

}
