package io.arconia.observation.opentelemetry.ai.opentelemetry;

import java.util.Set;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;

import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.observation.ToolCallingObservationContext;

import io.arconia.observation.opentelemetry.ai.GenAiContentDestination;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenTelemetryToolCallingObservationConvention}.
 */
class OpenTelemetryToolCallingObservationConventionTests {

    private final OpenTelemetryAiConventionsProperties properties = new OpenTelemetryAiConventionsProperties();
    private final OpenTelemetryToolCallingObservationConvention convention =
            new OpenTelemetryToolCallingObservationConvention(properties);

    @Test
    void contextualNameShouldIncludeToolName() {
        ToolCallingObservationContext context = createContext("get_weather", "Get weather", """
                {"location": "Paris}""");
        assertThat(convention.getContextualName(context)).isEqualTo("execute_tool get_weather");
    }

    @Test
    void shouldHaveLowCardinalityKeyValues() {
        ToolCallingObservationContext context = createContext("get_weather", "Get weather", "{}");

        KeyValues keyValues = convention.getLowCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(), "execute_tool"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(), "spring_ai"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_TOOL_NAME.getKey(), "get_weather"),
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_TOOL_TYPE.getKey(), "function"),
                KeyValue.of("spring.ai.kind", "tool_call")
        );
    }

    @Test
    void shouldHaveHighCardinalityKeyValuesWithDescription() {
        ToolCallingObservationContext context = createContext("get_weather", "Get the current weather", "{}");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_TOOL_DESCRIPTION.getKey(), "Get the current weather")
        );
    }

    @Test
    void shouldIncludeToolCallId() {
        ToolDefinition toolDefinition = ToolDefinition.builder()
                .name("get_weather")
                .description("Get weather")
                .inputSchema("{}")
                .build();
        ToolCallingObservationContext context = ToolCallingObservationContext.builder()
                .toolDefinition(toolDefinition)
                .toolCallArguments("{}")
                .toolCallId("call_abc123")
                .build();

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiIncubatingAttributes.GEN_AI_TOOL_CALL_ID.getKey(), "call_abc123")
        );
    }

    @Test
    void shouldNotIncludeToolCallIdWhenNotSupplied() {
        ToolCallingObservationContext context = createContext("get_weather", "Get weather", "{}");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiIncubatingAttributes.GEN_AI_TOOL_CALL_ID.getKey()));
    }

    @Test
    void shouldNotIncludeContentWhenDisabled() {
        properties.setCaptureContent(Set.of());
        ToolCallingObservationContext context = createContext("get_weather", "Get weather", """
                {"location": "Paris}""");
        context.setToolCallResult("rainy, 57°F");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiAttributes.GEN_AI_TOOL_CALL_ARGUMENTS));
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiAttributes.GEN_AI_TOOL_CALL_RESULT));
    }

    @Test
    void shouldNotIncludeContentWhenRecordedOnEventsOnly() {
        // Only model calls have an event for the content: tool content goes on span attributes or nowhere.
        properties.setCaptureContent(Set.of(GenAiContentDestination.SPAN_EVENTS, GenAiContentDestination.LOG_EVENTS));
        ToolCallingObservationContext context = createContext("get_weather", "Get weather", """
                {"location": "Paris"}""");
        context.setToolCallResult("rainy, 57°F");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiAttributes.GEN_AI_TOOL_CALL_ARGUMENTS));
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiAttributes.GEN_AI_TOOL_CALL_RESULT));
    }

    @Test
    void shouldIncludeContentWhenEnabled() {
        properties.setCaptureContent(Set.of(GenAiContentDestination.SPAN_ATTRIBUTES));
        ToolCallingObservationContext context = createContext("get_weather", "Get weather", """
                {"location": "Paris}""");
        context.setToolCallResult("rainy, 57°F");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(GenAiAttributes.GEN_AI_TOOL_CALL_ARGUMENTS, """
                        {"location": "Paris}"""),
                KeyValue.of(GenAiAttributes.GEN_AI_TOOL_CALL_RESULT, "rainy, 57°F")
        );
    }

    @Test
    void shouldHandleNullToolCallResult() {
        properties.setCaptureContent(Set.of(GenAiContentDestination.SPAN_ATTRIBUTES));
        ToolCallingObservationContext context = createContext("get_weather", "Get weather", "{}");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).noneSatisfy(kv ->
                assertThat(kv.getKey()).isEqualTo(GenAiAttributes.GEN_AI_TOOL_CALL_RESULT));
    }

    private ToolCallingObservationContext createContext(String name, String description, String arguments) {
        ToolDefinition toolDefinition = ToolDefinition.builder()
                .name(name)
                .description(description)
                .inputSchema("{}")
                .build();
        return ToolCallingObservationContext.builder()
                .toolDefinition(toolDefinition)
                .toolCallArguments(arguments)
                .build();
    }

}
