package io.arconia.observation.opentelemetry.ai.openllmetry;

import java.util.List;

import io.micrometer.common.KeyValue;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.advisor.observation.AdvisorObservationContext;
import org.springframework.ai.chat.client.observation.ChatClientObservationContext;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.observation.conventions.AiProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.observation.ToolCallingObservationContext;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenLLMetryWorkflowNameObservationHandler}.
 */
class OpenLLMetryWorkflowNameObservationHandlerTests {

    private static final KeyValue WORKFLOW_NAME = KeyValue.of("traceloop.workflow.name", "chat_client");

    private final OpenLLMetryWorkflowNameObservationHandler handler = new OpenLLMetryWorkflowNameObservationHandler();

    // A registry without handlers hands out no-op observations, which don't expose their context.
    private final ObservationRegistry registry = ObservationRegistry.create();

    {
        registry.observationConfig().observationHandler(context -> true);
    }

    @Test
    void shouldSupportModelToolAndAdvisorObservations() {
        assertThat(handler.supportsContext(chatModelContext())).isTrue();
        assertThat(handler.supportsContext(toolCallingContext())).isTrue();
        assertThat(handler.supportsContext(advisorContext())).isTrue();
        assertThat(handler.supportsContext(chatClientContext())).isFalse();
        assertThat(handler.supportsContext(new Observation.Context())).isFalse();
    }

    @Test
    void shouldRecordWorkflowNameInChatClientCall() {
        ChatModelObservationContext context = chatModelContext();
        context.setParentObservation(observation(chatClientContext()));

        handler.onStart(context);

        assertThat(context.getHighCardinalityKeyValues()).containsExactly(WORKFLOW_NAME);
    }

    @Test
    void shouldRecordWorkflowNameThroughIntermediateObservations() {
        AdvisorObservationContext advisorContext = advisorContext();
        advisorContext.setParentObservation(observation(chatClientContext()));
        ToolCallingObservationContext context = toolCallingContext();
        context.setParentObservation(observation(advisorContext));

        handler.onStart(context);

        assertThat(context.getHighCardinalityKeyValues()).containsExactly(WORKFLOW_NAME);
    }

    @Test
    void shouldNotRecordWorkflowNameOutsideChatClientCall() {
        ChatModelObservationContext context = chatModelContext();

        handler.onStart(context);

        assertThat(context.getHighCardinalityKeyValues()).isEmpty();
    }

    // Helpers

    private Observation observation(Observation.Context context) {
        return Observation.createNotStarted("parent", () -> context, registry);
    }

    private static ChatClientObservationContext chatClientContext() {
        return ChatClientObservationContext.builder()
                .request(ChatClientRequest.builder().prompt(Prompt.builder().content("Hello").build()).build())
                .build();
    }

    private static ChatModelObservationContext chatModelContext() {
        return ChatModelObservationContext.builder()
                .prompt(new Prompt(List.of(new UserMessage("Hello"))))
                .provider(AiProvider.SPRING_AI.value())
                .build();
    }

    private static ToolCallingObservationContext toolCallingContext() {
        return ToolCallingObservationContext.builder()
                .toolDefinition(ToolDefinition.builder().name("weather").description("Weather").inputSchema("{}").build())
                .toolCallArguments("{}")
                .build();
    }

    private static AdvisorObservationContext advisorContext() {
        return AdvisorObservationContext.builder()
                .advisorName("memory")
                .chatClientRequest(ChatClientRequest.builder().prompt(Prompt.builder().content("Hello").build()).build())
                .order(0)
                .build();
    }

}
