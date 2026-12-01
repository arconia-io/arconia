package io.arconia.observation.opentelemetry.ai.opentelemetry;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.junit.jupiter.api.Test;
import org.springframework.ai.audio.tts.observation.TextToSpeechModelObservationContext;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.EmptyUsage;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryTextToSpeechModelMeterObservationHandler}.
 */
class OpenTelemetryTextToSpeechModelMeterObservationHandlerTests {

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    private final OpenTelemetryTextToSpeechModelMeterObservationHandler handler =
            new OpenTelemetryTextToSpeechModelMeterObservationHandler(meterRegistry);

    @Test
    void shouldSupportTextToSpeechModelContextsOnly() {
        assertThat(handler.supportsContext(OpenTelemetryTextToSpeechModelObservationConventionTests.createContext("gpt-4o-mini-tts"))).isTrue();
        assertThat(handler.supportsContext(new Observation.Context())).isFalse();
    }

    @Test
    void shouldRecordTokenUsageAsDistributionSummaries() {
        TextToSpeechModelObservationContext context = OpenTelemetryTextToSpeechModelObservationConventionTests.createContext("gpt-4o-mini-tts");
        context.setResponse(OpenTelemetryTextToSpeechModelObservationConventionTests.createResponse(new DefaultUsage(30, 120, 150)));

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
    void shouldNotRecordTokenUsageWhenNotReported() {
        TextToSpeechModelObservationContext context = OpenTelemetryTextToSpeechModelObservationConventionTests.createContext("gpt-4o-mini-tts");
        context.setResponse(OpenTelemetryTextToSpeechModelObservationConventionTests.createResponse(new EmptyUsage()));

        handler.onStop(context);

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME).meters()).isEmpty();
    }

    @Test
    void shouldNotRecordTokenUsageWithoutResponse() {
        handler.onStop(OpenTelemetryTextToSpeechModelObservationConventionTests.createContext("gpt-4o-mini-tts"));

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME).meters()).isEmpty();
    }

}
