package io.arconia.observation.opentelemetry.ai.opentelemetry;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.decision.observation.DecisionModelObservationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryDecisionModelMeterObservationHandler}.
 */
class OpenTelemetryDecisionModelMeterObservationHandlerTests {

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    private final OpenTelemetryDecisionModelMeterObservationHandler handler =
            new OpenTelemetryDecisionModelMeterObservationHandler(meterRegistry);

    @Test
    void shouldSupportDecisionModelContextsOnly() {
        assertThat(handler.supportsContext(OpenTelemetryDecisionModelObservationConventionTests.createContext("gpt-5-mini"))).isTrue();
        assertThat(handler.supportsContext(new Observation.Context())).isFalse();
    }

    @Test
    void shouldRecordTokenUsageAsDistributionSummaries() {
        DecisionModelObservationContext context = OpenTelemetryDecisionModelObservationConventionTests.createContext("gpt-5-mini");
        context.setResponse(OpenTelemetryDecisionModelObservationConventionTests.createResponse(context, new DefaultUsage(50, 1, 51)));

        handler.onStop(context);

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME)
                .tag(GenAiIncubatingAttributes.GEN_AI_TOKEN_TYPE.getKey(), GenAiIncubatingAttributes.GenAiTokenTypeIncubatingValues.INPUT)
                .summary()).isNotNull().satisfies(summary -> assertThat(summary.totalAmount()).isEqualTo(50));
        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME)
                .tag(GenAiIncubatingAttributes.GEN_AI_TOKEN_TYPE.getKey(), GenAiIncubatingAttributes.GenAiTokenTypeIncubatingValues.OUTPUT)
                .summary()).isNotNull().satisfies(summary -> assertThat(summary.totalAmount()).isEqualTo(1));
        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME).counters()).isEmpty();
    }

    @Test
    void shouldNotRecordTokenUsageWhenNotReported() {
        DecisionModelObservationContext context = OpenTelemetryDecisionModelObservationConventionTests.createContext("gpt-5-mini");
        context.setResponse(OpenTelemetryDecisionModelObservationConventionTests.createResponse(context, new EmptyUsage()));

        handler.onStop(context);

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME).meters()).isEmpty();
    }

    @Test
    void shouldNotRecordTokenUsageWithoutResponse() {
        handler.onStop(OpenTelemetryDecisionModelObservationConventionTests.createContext("gpt-5-mini"));

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME).meters()).isEmpty();
    }

}
