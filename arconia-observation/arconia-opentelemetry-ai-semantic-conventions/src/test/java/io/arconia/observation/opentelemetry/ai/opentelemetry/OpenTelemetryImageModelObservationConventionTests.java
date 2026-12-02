package io.arconia.observation.opentelemetry.ai.opentelemetry;

import java.util.List;
import java.util.Set;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.image.Image;
import org.springframework.ai.image.ImageGeneration;
import org.springframework.ai.image.ImageOptionsBuilder;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.ImageResponse;
import org.springframework.ai.image.ImageResponseMetadata;
import org.springframework.ai.image.observation.ImageModelObservationContext;
import org.springframework.ai.observation.conventions.AiProvider;
import org.springframework.boot.test.json.BasicJsonTester;

import io.arconia.observation.opentelemetry.ai.GenAiContentDestination;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryImageModelObservationConvention}.
 */
class OpenTelemetryImageModelObservationConventionTests {

    private final BasicJsonTester json = new BasicJsonTester(getClass());

    private final OpenTelemetryAiConventionsProperties properties = new OpenTelemetryAiConventionsProperties();

    private final OpenTelemetryImageModelObservationConvention convention =
            new OpenTelemetryImageModelObservationConvention(properties);

    @Test
    void shouldHaveName() {
        assertThat(convention.getName())
                .isEqualTo(GenAiIncubatingMetrics.GEN_AI_CLIENT_OPERATION_DURATION_NAME);
    }

    @Test
    void contextualNameWhenModelIsDefined() {
        ImageModelObservationContext context = createContext("dall-e-3");
        assertThat(convention.getContextualName(context)).isEqualTo("image dall-e-3");
    }

    @Test
    void contextualNameWhenModelIsNotDefined() {
        ImageModelObservationContext context = createContext(null);
        assertThat(convention.getContextualName(context)).isEqualTo("image");
    }

    @Test
    void shouldHaveLowCardinalityKeyValues() {
        ImageModelObservationContext context = createContext("dall-e-3");

        assertThat(convention.getLowCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "image"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "openai"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey(), "dall-e-3")
        );
    }

    @Test
    void shouldOmitRequestModelWhenNotAvailable() {
        ImageModelObservationContext context = createContext(null);

        assertThat(convention.getLowCardinalityKeyValues(context))
                .noneMatch(keyValue -> KeyValue.NONE_VALUE.equals(keyValue.getValue()))
                .noneMatch(keyValue -> keyValue.getKey().equals(GenAiIncubatingAttributes.GEN_AI_REQUEST_MODEL.getKey()));
    }

    @Test
    void shouldHaveHighCardinalityKeyValuesWithRequestParams() {
        ImagePrompt prompt = new ImagePrompt("A sunset over the ocean",
                ImageOptionsBuilder.builder()
                        .model("dall-e-3")
                        .responseFormat("url")
                        .width(1024)
                        .height(1024)
                        .style("vivid")
                        .build());
        ImageModelObservationContext context = ImageModelObservationContext.builder()
                .imagePrompt(prompt)
                .provider(AiProvider.OPENAI.value())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of("gen_ai.request.image.response_format", "url"),
                KeyValue.of("gen_ai.request.image.size", "1024x1024"),
                KeyValue.of("gen_ai.request.image.style", "vivid")
        );
    }

    @Test
    void shouldHaveChoiceCountWhenMoreThanOneImageIsRequested() {
        ImagePrompt prompt = new ImagePrompt("A sunset over the ocean",
                ImageOptionsBuilder.builder().model("gpt-image-1").n(2).build());
        ImageModelObservationContext context = ImageModelObservationContext.builder()
                .imagePrompt(prompt)
                .provider(AiProvider.OPENAI.value())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_REQUEST_CHOICE_COUNT.getKey(), "2"));
    }

    @Test
    void shouldNotHaveChoiceCountWhenOneImageIsRequested() {
        ImagePrompt prompt = new ImagePrompt("A sunset over the ocean",
                ImageOptionsBuilder.builder().model("gpt-image-1").n(1).build());
        ImageModelObservationContext context = ImageModelObservationContext.builder()
                .imagePrompt(prompt)
                .provider(AiProvider.OPENAI.value())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneMatch(keyValue ->
                keyValue.getKey().equals(GenAiIncubatingAttributes.GEN_AI_REQUEST_CHOICE_COUNT.getKey()));
    }

    @Test
    void shouldHaveTokenUsageWhenReported() {
        ImageModelObservationContext context = createContext("gpt-image-1");
        ImageResponseMetadata metadata = new ImageResponseMetadata();
        metadata.setUsage(new DefaultUsage(20, 4000, 4020));
        context.setResponse(new ImageResponse(List.of(new ImageGeneration(new Image("https://example.com/sunset.png", null))),
                metadata));

        assertThat(convention.getHighCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_INPUT_TOKENS.getKey(), "20"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(), "4000"));
    }

    @Test
    void shouldAlwaysHaveOutputTypeImage() {
        ImageModelObservationContext context = createContext("dall-e-3");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(),
                        GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.IMAGE));
    }

    @Test
    void shouldNotCapturePromptByDefault() {
        assertThat(convention.getHighCardinalityKeyValues(createContext("dall-e-3"))).extracting(KeyValue::getKey)
                .doesNotContain(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey());
    }

    @Test
    void shouldCapturePromptAsInputMessage() {
        properties.setCaptureContent(Set.of(GenAiContentDestination.SPAN_ATTRIBUTES));

        KeyValues keyValues = convention.getHighCardinalityKeyValues(createContext("dall-e-3"));

        assertThat(json.from(keyValue(keyValues, GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey()))).isStrictlyEqualToJson("""
                [{"role": "user", "parts": [{"type": "text", "content": "A sunset over the ocean"}]}]
                """);
    }

    @Test
    void shouldNotCapturePromptWhenContentGoesToEvents() {
        properties.setCaptureContent(Set.of(GenAiContentDestination.LOG_EVENTS));

        assertThat(convention.getHighCardinalityKeyValues(createContext("dall-e-3"))).extracting(KeyValue::getKey)
                .doesNotContain(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey());
    }

    // Helpers

    private static String keyValue(KeyValues keyValues, String key) {
        return keyValues.stream()
                .filter(keyValue -> keyValue.getKey().equals(key))
                .map(KeyValue::getValue)
                .findFirst()
                .orElseThrow();
    }

    private ImageModelObservationContext createContext(String model) {
        var optionsBuilder = ImageOptionsBuilder.builder();
        if (model != null) {
            optionsBuilder.model(model);
        }
        ImagePrompt prompt = new ImagePrompt("A sunset over the ocean", optionsBuilder.build());
        return ImageModelObservationContext.builder()
                .imagePrompt(prompt)
                .provider(AiProvider.OPENAI.value())
                .build();
    }

}
