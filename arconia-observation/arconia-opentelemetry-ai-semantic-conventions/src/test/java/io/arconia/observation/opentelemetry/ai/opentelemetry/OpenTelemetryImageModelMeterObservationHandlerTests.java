package io.arconia.observation.opentelemetry.ai.opentelemetry;

import java.util.List;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.micrometer.observation.Observation;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.image.Image;
import org.springframework.ai.image.ImageGeneration;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import org.springframework.ai.image.ImageResponseMetadata;
import org.springframework.ai.image.observation.ImageModelObservationContext;
import org.springframework.ai.observation.conventions.AiProvider;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryImageModelMeterObservationHandler}.
 */
class OpenTelemetryImageModelMeterObservationHandlerTests {

    private final SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();

    private final OpenTelemetryImageModelMeterObservationHandler handler =
            new OpenTelemetryImageModelMeterObservationHandler(meterRegistry);

    @Test
    void shouldSupportImageModelContextsOnly() {
        assertThat(handler.supportsContext(createContext())).isTrue();
        assertThat(handler.supportsContext(new Observation.Context())).isFalse();
    }

    @Test
    void shouldRecordTokenUsageAsDistributionSummaries() {
        ImageModelObservationContext context = createContext();
        context.setResponse(createResponse(new DefaultUsage(20, 4000, 4020)));

        handler.onStop(context);

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME)
                .tag(GenAiIncubatingAttributes.GEN_AI_TOKEN_TYPE.getKey(), GenAiIncubatingAttributes.GenAiTokenTypeIncubatingValues.INPUT)
                .summary()).isNotNull().satisfies(summary -> assertThat(summary.totalAmount()).isEqualTo(20));
        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME)
                .tag(GenAiIncubatingAttributes.GEN_AI_TOKEN_TYPE.getKey(), GenAiIncubatingAttributes.GenAiTokenTypeIncubatingValues.OUTPUT)
                .summary()).isNotNull().satisfies(summary -> assertThat(summary.totalAmount()).isEqualTo(4000));
        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME).counters()).isEmpty();
    }

    @Test
    void shouldNotRecordTokenUsageWhenNotReported() {
        ImageModelObservationContext context = createContext();
        context.setResponse(createResponse(new EmptyUsage()));

        handler.onStop(context);

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME).meters()).isEmpty();
    }

    @Test
    void shouldNotRecordTokenUsageWithoutResponse() {
        handler.onStop(createContext());

        assertThat(meterRegistry.find(GenAiIncubatingMetrics.GEN_AI_CLIENT_TOKEN_USAGE_NAME).meters()).isEmpty();
    }

    private static ImageModelObservationContext createContext() {
        return ImageModelObservationContext.builder()
                .imagePrompt(new ImagePrompt("A sunset over the ocean"))
                .provider(AiProvider.OPENAI.value())
                .build();
    }

    private static ImageResponse createResponse(Usage usage) {
        ImageResponseMetadata metadata = new ImageResponseMetadata();
        metadata.setUsage(usage);
        return new ImageResponse(List.of(new ImageGeneration(new Image("https://example.com/sunset.png", null))), metadata);
    }

}
