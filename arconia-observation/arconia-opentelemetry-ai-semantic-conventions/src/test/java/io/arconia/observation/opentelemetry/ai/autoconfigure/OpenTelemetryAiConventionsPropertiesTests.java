package io.arconia.observation.opentelemetry.ai.autoconfigure;

import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import io.arconia.observation.opentelemetry.ai.GenAiContentDestination;
import io.arconia.observation.opentelemetry.ai.GenAiConventionFlavor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link OpenTelemetryAiConventionsProperties}.
 */
class OpenTelemetryAiConventionsPropertiesTests {

    private final OpenTelemetryAiConventionsProperties properties = new OpenTelemetryAiConventionsProperties();

    @Nested
    class ContentCapturing {

        @Test
        void shouldNotCaptureContentByDefaultForOpenTelemetryFlavor() {
            assertThat(properties.contentDestinations()).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(value = GenAiConventionFlavor.class, names = "OPENTELEMETRY", mode = EnumSource.Mode.EXCLUDE)
        void shouldCaptureContentOnSpanAttributesByDefaultForOtherFlavors(GenAiConventionFlavor flavor) {
            properties.setFlavor(flavor);

            assertThat(properties.contentDestinations()).containsExactly(GenAiContentDestination.SPAN_ATTRIBUTES);
        }

        @Test
        void shouldUseConfiguredDestinations() {
            properties.setCaptureContent(Set.of(GenAiContentDestination.SPAN_ATTRIBUTES, GenAiContentDestination.LOG_EVENTS));

            assertThat(properties.capturesContentIn(GenAiContentDestination.SPAN_ATTRIBUTES)).isTrue();
            assertThat(properties.capturesContentIn(GenAiContentDestination.LOG_EVENTS)).isTrue();
            assertThat(properties.capturesContentIn(GenAiContentDestination.SPAN_EVENTS)).isFalse();
        }

        @Test
        void shouldNotCaptureContentWhenConfiguredEmpty() {
            properties.setFlavor(GenAiConventionFlavor.LANGFUSE);
            properties.setCaptureContent(Set.of());

            assertThat(properties.contentDestinations()).isEmpty();
        }

    }

    @Nested
    class Binding {

        @Test
        void shouldBindSeveralDestinations() {
            OpenTelemetryAiConventionsProperties bound = bind(Map.of("capture-content", "span-attributes,span-events"));

            assertThat(bound.getCaptureContent())
                    .containsExactlyInAnyOrder(GenAiContentDestination.SPAN_ATTRIBUTES, GenAiContentDestination.SPAN_EVENTS);
        }

        @Test
        void shouldBindEmptyValueToNoDestinations() {
            OpenTelemetryAiConventionsProperties bound = bind(Map.of("flavor", "langfuse", "capture-content", ""));

            assertThat(bound.getCaptureContent()).isEmpty();
            assertThat(bound.contentDestinations()).isEmpty();
        }

        @Test
        void shouldLeaveDestinationsUnsetWhenNotConfigured() {
            OpenTelemetryAiConventionsProperties bound = bind(Map.of("flavor", "langfuse"));

            assertThat(bound.getCaptureContent()).isNull();
            assertThat(bound.contentDestinations()).containsExactly(GenAiContentDestination.SPAN_ATTRIBUTES);
        }

        private OpenTelemetryAiConventionsProperties bind(Map<String, String> values) {
            var source = new MapConfigurationPropertySource();
            values.forEach((key, value) -> source.put(OpenTelemetryAiConventionsProperties.CONFIG_PREFIX + "." + key, value));
            return new Binder(source)
                    .bindOrCreate(OpenTelemetryAiConventionsProperties.CONFIG_PREFIX, Bindable.of(OpenTelemetryAiConventionsProperties.class));
        }

    }

    @Nested
    class Validation {

        @ParameterizedTest
        @EnumSource(GenAiContentDestination.class)
        void shouldAcceptEveryDestinationForOpenTelemetryFlavor(GenAiContentDestination destination) {
            properties.setCaptureContent(Set.of(destination));

            assertThatNoException().isThrownBy(properties::afterPropertiesSet);
        }

        @ParameterizedTest
        @EnumSource(value = GenAiConventionFlavor.class, names = "OPENTELEMETRY", mode = EnumSource.Mode.EXCLUDE)
        void shouldAcceptSpanAttributesOrNothingForOtherFlavors(GenAiConventionFlavor flavor) {
            properties.setFlavor(flavor);

            properties.setCaptureContent(Set.of(GenAiContentDestination.SPAN_ATTRIBUTES));
            assertThatNoException().isThrownBy(properties::afterPropertiesSet);

            properties.setCaptureContent(Set.of());
            assertThatNoException().isThrownBy(properties::afterPropertiesSet);
        }

        @Test
        void shouldRejectUnsupportedDestinationsForOtherFlavors() {
            properties.setFlavor(GenAiConventionFlavor.LANGFUSE);
            properties.setCaptureContent(Set.of(GenAiContentDestination.SPAN_ATTRIBUTES, GenAiContentDestination.LOG_EVENTS));

            assertThatThrownBy(properties::afterPropertiesSet)
                    .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                    .hasMessageContaining("arconia.observations.conventions.opentelemetry.ai.capture-content")
                    .hasMessageContaining("span-attributes, log-events")
                    .hasMessageContaining("The langfuse flavor supports only these destinations: span-attributes");
        }

    }

}
