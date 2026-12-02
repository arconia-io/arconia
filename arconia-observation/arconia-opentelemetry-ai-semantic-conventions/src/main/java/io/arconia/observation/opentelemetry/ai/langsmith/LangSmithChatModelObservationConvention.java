package io.arconia.observation.opentelemetry.ai.langsmith;

import java.util.List;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;

import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.util.CollectionUtils;

import io.arconia.observation.opentelemetry.ai.GenAiContentDestination;
import io.arconia.core.annotations.Incubating;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.opentelemetry.OpenTelemetryChatModelObservationConvention;
import io.arconia.observation.opentelemetry.ai.shared.GenAiContent;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;

/**
 * LangSmith flavor of {@link OpenTelemetryChatModelObservationConvention}.
 *
 * @see <a href="https://docs.langchain.com/langsmith/trace-with-opentelemetry">LangSmith</a>
 */
@Incubating
public final class LangSmithChatModelObservationConvention extends OpenTelemetryChatModelObservationConvention {

    public LangSmithChatModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        super(properties);
    }

    // LOW CARDINALITY

    @Override
    protected KeyValue aiProvider(ChatModelObservationContext context) {
        return KeyValue.of(LangSmithAttributes.GEN_AI_SYSTEM,
                GenAiConventionsConverter.toLangSmithProviderName(context.getOperationMetadata().provider()));
    }

    // HIGH CARDINALITY

    @Override
    public KeyValues getHighCardinalityKeyValues(ChatModelObservationContext context) {
        return super.getHighCardinalityKeyValues(context).and(langSmithSpanKind(context));
    }

    private KeyValue langSmithSpanKind(ChatModelObservationContext context) {
        return KeyValue.of(LangSmithAttributes.LANGSMITH_SPAN_KIND,
                GenAiConventionsConverter.toLangSmithSpanKind(context.getOperationMetadata().operationType()));
    }

    /**
     * Records the tool definitions when they are captured, otherwise keeps the tool names Spring AI records by default.
     */
    @Override
    protected KeyValues requestTools(KeyValues keyValues, ChatModelObservationContext context) {
        if (!getProperties().capturesContentIn(GenAiContentDestination.SPAN_ATTRIBUTES)) {
            return super.requestTools(keyValues, context);
        }
        var toolDefinitions = GenAiContent.toolDefinitions(context.getRequest().getOptions());
        if (toolDefinitions.isEmpty()) {
            return keyValues;
        }
        return keyValues.and(LangSmithAttributes.TOOLS, getJsonHelper().toJson(toolDefinitions));
    }

    @Override
    protected KeyValues usageInputTokens(KeyValues keyValues, ChatModelObservationContext context) {
        // LangSmith requires integer input tokens, but Micrometer only supports Strings.
        // Therefore, the token usage is captured via OpenTelemetry APIs directly.
        return keyValues;
    }

    @Override
    protected KeyValues usageOutputTokens(KeyValues keyValues, ChatModelObservationContext context) {
        // LangSmith requires integer output tokens, but Micrometer only supports Strings.
        // Therefore, the token usage is captured via OpenTelemetry APIs directly.
        return keyValues;
    }

    @Override
    protected KeyValues usageReasoningOutputTokens(KeyValues keyValues, ChatModelObservationContext context) {
        // LangSmith requires integer reasoning tokens, but Micrometer only supports Strings.
        // Therefore, the token usage is captured via OpenTelemetry APIs directly.
        return keyValues;
    }

    @Override
    protected KeyValues usageTotalTokens(KeyValues keyValues, ChatModelObservationContext context) {
        // LangSmith requires integer total tokens, but Micrometer only supports Strings.
        // Therefore, the token usage is captured via OpenTelemetry APIs directly.
        return keyValues;
    }

    @Override
    protected KeyValues usageCacheReadInputTokens(KeyValues keyValues, ChatModelObservationContext context) {
        // LangSmith requires integer cache read tokens, but Micrometer only supports Strings.
        // Therefore, the token usage is captured via OpenTelemetry APIs directly.
        return keyValues;
    }

    @Override
    protected KeyValues usageCacheWriteInputTokens(KeyValues keyValues, ChatModelObservationContext context) {
        // LangSmith requires integer cache creation tokens, but Micrometer only supports Strings.
        // Therefore, the token usage is captured via OpenTelemetry APIs directly.
        return keyValues;
    }

    @Override
    protected KeyValues inputMessages(KeyValues keyValues, ChatModelObservationContext context) {
        // LangSmith reads the inputs of the run from gen_ai.prompt, as the LangSmith SDKs record them.
        // Message events would place the assistant and tool messages of the conversation among the outputs.
        List<Message> messages = context.getRequest().getInstructions();
        if (CollectionUtils.isEmpty(messages)) {
            return keyValues;
        }
        return keyValues.and(LangSmithAttributes.GEN_AI_PROMPT,
                getJsonHelper().toJson(LangSmithMessages.fromMessages(messages)));
    }

    @Override
    protected KeyValues outputMessages(KeyValues keyValues, ChatModelObservationContext context) {
        if (context.getResponse() == null || CollectionUtils.isEmpty(context.getResponse().getResults())) {
            return keyValues;
        }
        return keyValues.and(LangSmithAttributes.GEN_AI_COMPLETION,
                getJsonHelper().toJson(LangSmithMessages.fromGenerations(context.getResponse().getResults())));
    }

}
