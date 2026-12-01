package io.arconia.observation.opentelemetry.ai.opentelemetry;

import java.util.List;
import java.util.StringJoiner;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.opentelemetry.semconv.incubating.GenAiIncubatingAttributes;
import io.opentelemetry.semconv.incubating.GenAiIncubatingMetrics;
import io.opentelemetry.semconv.incubating.OpenaiIncubatingAttributes;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.observation.ChatModelObservationContext;
import org.springframework.ai.chat.observation.ChatModelObservationConvention;
import org.springframework.ai.chat.observation.DefaultChatModelObservationConvention;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.model.tool.StructuredOutputChatOptions;
import org.springframework.ai.util.JsonHelper;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Incubating;
import io.arconia.observation.ai.provider.AiProviderOptions;
import io.arconia.observation.ai.provider.AiProviderUsage;
import io.arconia.observation.ai.provider.OpenAiProviderOptions;
import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsProperties;
import io.arconia.observation.opentelemetry.ai.shared.GenAiAttributes;
import io.arconia.observation.opentelemetry.ai.shared.GenAiContent;
import io.arconia.observation.opentelemetry.ai.shared.GenAiConventionsConverter;
import io.arconia.observation.opentelemetry.ai.shared.GenAiUsage;

/**
 * Base {@link ChatModelObservationConvention} implementing OpenTelemetry Semantic Conventions for Generative AI.
 * Subclasses for other flavors override only what differs.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/gen-ai/">OpenTelemetry Semantic Conventions for Generative AI</a>
 */
@Incubating
public class OpenTelemetryChatModelObservationConvention extends DefaultChatModelObservationConvention {

    protected final JsonHelper jsonHelper = new JsonHelper();

    private final OpenTelemetryAiConventionsProperties properties;

    public OpenTelemetryChatModelObservationConvention(OpenTelemetryAiConventionsProperties properties) {
        this.properties = properties;
    }

    protected OpenTelemetryAiConventionsProperties getProperties() {
        return properties;
    }

    @Override
    public String getName() {
        return GenAiIncubatingMetrics.GEN_AI_CLIENT_OPERATION_DURATION_NAME;
    }

    @Override
    public KeyValues getLowCardinalityKeyValues(ChatModelObservationContext context) {
        return GenAiConventionsConverter.withoutNoneValues(super.getLowCardinalityKeyValues(context));
    }

    /**
     * Reports the finish reasons with the well-known values of the conventions, such as {@code stop} instead of
     * the {@code STOP} reported by some providers.
     */
    @Override
    protected KeyValues responseFinishReasons(KeyValues keyValues, ChatModelObservationContext context) {
        if (context.getResponse() == null || CollectionUtils.isEmpty(context.getResponse().getResults())) {
            return keyValues;
        }
        List<String> finishReasons = context.getResponse().getResults().stream()
                .map(generation -> generation.getMetadata().getFinishReason())
                .filter(StringUtils::hasText)
                .map(GenAiConventionsConverter::toFinishReason)
                .toList();
        if (finishReasons.isEmpty()) {
            return keyValues;
        }
        StringJoiner joiner = new StringJoiner(", ", "[", "]");
        finishReasons.forEach(finishReason -> joiner.add("\"" + finishReason + "\""));
        return keyValues.and(GenAiIncubatingAttributes.GEN_AI_RESPONSE_FINISH_REASONS.getKey(), joiner.toString());
    }

    @Override
    public String getContextualName(ChatModelObservationContext context) {
        ChatOptions options = context.getRequest().getOptions();
        String operationName = GenAiConventionsConverter.toOperationName(context.getOperationMetadata().operationType());
        if (options != null && StringUtils.hasText(options.getModel())) {
            return "%s %s".formatted(operationName, options.getModel());
        }
        return operationName;
    }

    // LOW CARDINALITY

    @Override
    protected KeyValue aiOperationType(ChatModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_OPERATION_NAME.getKey(),
                GenAiConventionsConverter.toOperationName(context.getOperationMetadata().operationType()));
    }

    @Override
    protected KeyValue aiProvider(ChatModelObservationContext context) {
        return KeyValue.of(GenAiIncubatingAttributes.GEN_AI_PROVIDER_NAME.getKey(),
                GenAiConventionsConverter.toProviderName(context.getOperationMetadata().provider()));
    }

    // HIGH CARDINALITY

    @Override
    public KeyValues getHighCardinalityKeyValues(ChatModelObservationContext context) {
        var keyValues = super.getHighCardinalityKeyValues(context);
        keyValues = outputType(keyValues, context);
        keyValues = requestSeed(keyValues, context);
        keyValues = requestChoiceCount(keyValues, context);
        keyValues = usageReasoningOutputTokens(keyValues, context);
        keyValues = openAiAttributes(keyValues, context);
        if (properties.capturesMessageContent() && recordsContentOnSpanAttributes()) {
            keyValues = inputMessages(keyValues, context);
            keyValues = outputMessages(keyValues, context);
        }
        return keyValues;
    }

    private boolean recordsContentOnSpanAttributes() {
        return properties.contentDestination() == OpenTelemetryAiConventionsProperties.InferenceContentDestination.SPAN_ATTRIBUTES;
    }

    // Generic attributes read from the provider options too

    /**
     * Records the output type, reading from the provider options too, since the generic options only tell about the
     * structured output with a schema: JSON output without a schema and speech output are only in the provider options.
     */
    private KeyValues outputType(KeyValues keyValues, ChatModelObservationContext context) {
        ChatOptions options = context.getRequest().getOptions();
        String outputType = GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.TEXT;
        if (AiProviderOptions.requestsSpeechOutput(options)) {
            outputType = GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.SPEECH;
        } else if (hasOutputSchema(options) || AiProviderOptions.requestsJsonOutput(options)) {
            outputType = GenAiIncubatingAttributes.GenAiOutputTypeIncubatingValues.JSON;
        }
        return keyValues.and(GenAiIncubatingAttributes.GEN_AI_OUTPUT_TYPE.getKey(), outputType);
    }

    private static boolean hasOutputSchema(@Nullable ChatOptions options) {
        return options instanceof StructuredOutputChatOptions structuredOutputOptions
                && structuredOutputOptions.getOutputSchema() != null;
    }

    private KeyValues requestSeed(KeyValues keyValues, ChatModelObservationContext context) {
        Integer seed = AiProviderOptions.seed(context.getRequest().getOptions());
        if (seed == null) {
            return keyValues;
        }
        return keyValues.and(GenAiIncubatingAttributes.GEN_AI_REQUEST_SEED.getKey(), String.valueOf(seed));
    }

    /**
     * Records the number of candidate completions only when it isn't 1, as the conventions require.
     */
    private KeyValues requestChoiceCount(KeyValues keyValues, ChatModelObservationContext context) {
        Integer choiceCount = AiProviderOptions.choiceCount(context.getRequest().getOptions());
        if (choiceCount == null || choiceCount == 1) {
            return keyValues;
        }
        return keyValues.and(GenAiIncubatingAttributes.GEN_AI_REQUEST_CHOICE_COUNT.getKey(), String.valueOf(choiceCount));
    }

    // Request

    /**
     * Records the tool definitions when they are captured on span attributes, otherwise keeps the tool names
     * Spring AI records by default: the names aren't content, and they still tell which tools a call could use.
     */
    @Override
    protected KeyValues requestTools(KeyValues keyValues, ChatModelObservationContext context) {
        if (!properties.capturesToolDefinitions() || !recordsContentOnSpanAttributes()) {
            return super.requestTools(keyValues, context);
        }
        var toolDefinitions = GenAiContent.toolDefinitions(context.getRequest().getOptions());
        if (toolDefinitions.isEmpty()) {
            return keyValues;
        }
        return keyValues.and(GenAiAttributes.GEN_AI_TOOL_DEFINITIONS.getKey(), jsonHelper.toJson(toolDefinitions));
    }

    // Usage

    @Override
    protected KeyValues usageInputTokens(KeyValues keyValues, ChatModelObservationContext context) {
        return isUsageReported(context) ? super.usageInputTokens(keyValues, context) : keyValues;
    }

    /**
     * Records the output tokens including the reasoning tokens, as the conventions require, also for the providers
     * whose usage leaves them out.
     */
    @Override
    protected KeyValues usageOutputTokens(KeyValues keyValues, ChatModelObservationContext context) {
        Integer outputTokens = isUsageReported(context) ? AiProviderUsage.outputTokens(usage(context)) : null;
        if (outputTokens == null) {
            return keyValues;
        }
        return keyValues.and(GenAiIncubatingAttributes.GEN_AI_USAGE_OUTPUT_TOKENS.getKey(), String.valueOf(outputTokens));
    }

    @Override
    protected KeyValues usageTotalTokens(KeyValues keyValues, ChatModelObservationContext context) {
        return isUsageReported(context) ? super.usageTotalTokens(keyValues, context) : keyValues;
    }

    /**
     * Whether the provider reported the token usage. Otherwise, Spring AI records the zeros of the usage it falls
     * back to as if they were actual counts.
     */
    private static boolean isUsageReported(ChatModelObservationContext context) {
        return !GenAiUsage.isUnreported(usage(context));
    }

    private static @Nullable Usage usage(ChatModelObservationContext context) {
        return context.getResponse() != null ? context.getResponse().getMetadata().getUsage() : null;
    }

    // Generic attributes read from the provider usage

    protected KeyValues usageReasoningOutputTokens(KeyValues keyValues, ChatModelObservationContext context) {
        Long reasoningTokens = AiProviderUsage.reasoningOutputTokens(usage(context));
        if (reasoningTokens == null) {
            return keyValues;
        }
        return keyValues.and(GenAiIncubatingAttributes.GEN_AI_USAGE_REASONING_OUTPUT_TOKENS.getKey(),
                String.valueOf(reasoningTokens));
    }

    // OpenAI attributes (openai.*)

    /**
     * Records the attributes that the conventions define for the OpenAI spans, read from the options of the OpenAI
     * chat models. The service tier is recorded only when it isn't {@code auto}, as the conventions require.
     */
    private KeyValues openAiAttributes(KeyValues keyValues, ChatModelObservationContext context) {
        ChatOptions options = context.getRequest().getOptions();
        String apiType = OpenAiProviderOptions.apiType(options);
        if (apiType != null) {
            keyValues = keyValues.and(OpenaiIncubatingAttributes.OPENAI_API_TYPE.getKey(), apiType);
        }
        String serviceTier = OpenAiProviderOptions.serviceTier(options);
        if (StringUtils.hasText(serviceTier)
                && !OpenaiIncubatingAttributes.OpenaiRequestServiceTierIncubatingValues.AUTO.equals(serviceTier)) {
            keyValues = keyValues.and(OpenaiIncubatingAttributes.OPENAI_REQUEST_SERVICE_TIER.getKey(), serviceTier);
        }
        return keyValues;
    }

    // Content

    protected KeyValues inputMessages(KeyValues keyValues, ChatModelObservationContext context) {
        List<Message> messages = context.getRequest().getInstructions();
        if (CollectionUtils.isEmpty(messages)) {
            return keyValues;
        }
        var inputMessages = GenAiContent.fromMessages(messages);
        if (!inputMessages.isEmpty()) {
            return keyValues.and(GenAiAttributes.GEN_AI_INPUT_MESSAGES.getKey(), jsonHelper.toJson(inputMessages));
        }
        return keyValues;
    }

    protected KeyValues outputMessages(KeyValues keyValues, ChatModelObservationContext context) {
        if (context.getResponse() == null || CollectionUtils.isEmpty(context.getResponse().getResults())) {
            return keyValues;
        }
        var outputMessages = GenAiContent.fromGenerations(context.getResponse().getResults());
        if (!outputMessages.isEmpty()) {
            return keyValues.and(GenAiAttributes.GEN_AI_OUTPUT_MESSAGES.getKey(), jsonHelper.toJson(outputMessages));
        }
        return keyValues;
    }

}
