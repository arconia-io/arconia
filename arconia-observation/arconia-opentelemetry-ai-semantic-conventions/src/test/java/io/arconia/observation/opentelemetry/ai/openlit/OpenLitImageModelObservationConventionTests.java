package io.arconia.observation.opentelemetry.ai.openlit;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.junit.jupiter.api.Test;
import org.springframework.ai.image.ImageOptionsBuilder;
import org.springframework.ai.image.ImagePrompt;
import org.springframework.ai.image.observation.ImageModelObservationContext;
import org.springframework.ai.observation.conventions.AiProvider;

import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenLitImageModelObservationConvention}.
 */
class OpenLitImageModelObservationConventionTests {

    private final OpenTelemetryAiConventionsProperties properties = new OpenTelemetryAiConventionsProperties();

    private final OpenLitImageModelObservationConvention convention =
            new OpenLitImageModelObservationConvention(properties);

    @Test
    void shouldHaveName() {
        assertThat(convention.getName())
                .isEqualTo("gen_ai.client.operation.duration");
    }

    @Test
    void contextualNameWhenModelIsDefined() {
        ImageModelObservationContext context = createContext("dall-e-3");
        assertThat(convention.getContextualName(context)).isEqualTo("image dall-e-3");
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
    void shouldUseOpenLitProviderNameForGoogleGenAi() {
        ImageModelObservationContext context = ImageModelObservationContext.builder()
                .imagePrompt(new ImagePrompt("A sunset over the ocean", ImageOptionsBuilder.builder().model("imagen").build()))
                .provider(AiProvider.GOOGLE_GENAI_AI.value())
                .build();

        assertThat(convention.getLowCardinalityKeyValues(context)).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "gcp.gemini")
        );
    }

    @Test
    void shouldUseImageSizeKeyWithUnderscoreSeparator() {
        ImagePrompt prompt = new ImagePrompt("A sunset over the ocean",
                ImageOptionsBuilder.builder()
                        .model("dall-e-3")
                        .width(1024)
                        .height(1024)
                        .build());
        ImageModelObservationContext context = ImageModelObservationContext.builder()
                .imagePrompt(prompt)
                .provider(AiProvider.OPENAI.value())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(OpenLitAttributes.GEN_AI_REQUEST_IMAGE_SIZE, "1024x1024")
        );
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo("gen_ai.request.image.size"));
    }

    @Test
    void shouldUseImageStyleKeyWithUnderscoreSeparator() {
        ImagePrompt prompt = new ImagePrompt("A sunset over the ocean",
                ImageOptionsBuilder.builder()
                        .model("dall-e-3")
                        .style("vivid")
                        .build());
        ImageModelObservationContext context = ImageModelObservationContext.builder()
                .imagePrompt(prompt)
                .provider(AiProvider.OPENAI.value())
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(OpenLitAttributes.GEN_AI_REQUEST_IMAGE_STYLE, "vivid")
        );
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo("gen_ai.request.image.style"));
    }

    @Test
    void shouldNotIncludeImageSizeWhenNotSet() {
        ImageModelObservationContext context = createContext("dall-e-3");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(OpenLitAttributes.GEN_AI_REQUEST_IMAGE_SIZE));
    }

    @Test
    void shouldNotIncludeImageStyleWhenNotSet() {
        ImageModelObservationContext context = createContext("dall-e-3");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(OpenLitAttributes.GEN_AI_REQUEST_IMAGE_STYLE));
    }

    @Test
    void shouldAlwaysHaveOutputTypeImage() {
        ImageModelObservationContext context = createContext("dall-e-3");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(),
                        GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.IMAGE));
    }

    // Helpers

    private ImageModelObservationContext createContext(String model) {
        ImagePrompt prompt = new ImagePrompt("A sunset over the ocean",
                ImageOptionsBuilder.builder().model(model).build());
        return ImageModelObservationContext.builder()
                .imagePrompt(prompt)
                .provider(AiProvider.OPENAI.value())
                .build();
    }

}
