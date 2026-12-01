package io.arconia.observation.openinference.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.arize.semconv.trace.SemanticConventions;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.part.TextPart;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.decision.DecisionOptions;
import org.springframework.ai.decision.DecisionResponse;
import org.springframework.ai.decision.DecisionResult;
import org.springframework.ai.decision.answer.ChoiceAnswer;
import org.springframework.ai.decision.answer.DecisionAnswer;
import org.springframework.ai.decision.answer.RefusalAnswer;
import org.springframework.ai.decision.answer.ScoreAnswer;
import org.springframework.ai.decision.answer.YesNoAnswer;
import org.springframework.ai.decision.input.ConversationInput;
import org.springframework.ai.decision.input.DecisionInput;
import org.springframework.ai.decision.input.FieldsInput;
import org.springframework.ai.decision.input.TextInput;
import org.springframework.ai.decision.observation.DecisionModelObservationContext;
import org.springframework.ai.decision.observation.DefaultDecisionModelObservationConvention;
import org.springframework.ai.decision.question.ChoiceQuestion;
import org.springframework.ai.decision.question.DecisionQuestion;
import org.springframework.ai.decision.question.ScoreLevel;
import org.springframework.ai.decision.question.ScoreQuestion;
import org.springframework.ai.decision.question.YesNoQuestion;
import org.springframework.ai.util.JsonHelper;
import org.springframework.util.MimeTypeUtils;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Incubating;

/**
 * Convention for the calls to decision models, recorded as {@code DECISION} spans following the OpenInference
 * specification. The input and the questions are recorded as JSON in {@code input.value}, and the answers with
 * their probabilities in {@code output.value}. As the specification requires, the {@code llm.*} attributes aren't
 * used, and the token counts are recorded only when the provider reports them.
 *
 * @see <a href="https://github.com/Arize-ai/openinference/blob/main/spec/spans/decision.md">OpenInference: Decision Spans</a>
 */
@Incubating
public final class OpenInferenceDecisionModelObservationConvention extends DefaultDecisionModelObservationConvention {

    private final JsonHelper jsonHelper = new JsonHelper();

    private final OpenInferenceOptions openInferenceOptions;

    public OpenInferenceDecisionModelObservationConvention(OpenInferenceOptions openInferenceOptions) {
        this.openInferenceOptions = openInferenceOptions;
    }

    // LOW CARDINALITY

    @Override
    public KeyValues getLowCardinalityKeyValues(DecisionModelObservationContext context) {
        String provider = context.getOperationMetadata().provider();
        KeyValues keyValues = KeyValues.of(
                KeyValue.of(SemanticConventions.OPENINFERENCE_SPAN_KIND, SemanticConventions.OpenInferenceSpanKind.DECISION.getValue()),
                KeyValue.of(SemanticConventions.DECISION_SYSTEM, OpenInferenceConventionsConverters.toDecisionSystem(provider)),
                KeyValue.of(SemanticConventions.DECISION_PROVIDER, OpenInferenceConventionsConverters.toDecisionProvider(provider)));
        String modelName = modelName(context);
        return modelName != null ? keyValues.and(SemanticConventions.DECISION_MODEL_NAME, modelName) : keyValues;
    }

    /**
     * Returns the model that answered when the provider reports it, otherwise the requested one.
     */
    private static @Nullable String modelName(DecisionModelObservationContext context) {
        String responseModel = answeringModel(context);
        return responseModel != null ? responseModel : requestedModel(context);
    }

    private static @Nullable String requestedModel(DecisionModelObservationContext context) {
        DecisionOptions options = context.getRequest().getOptions();
        return options != null && StringUtils.hasText(options.getModel()) ? options.getModel() : null;
    }

    private static @Nullable String answeringModel(DecisionModelObservationContext context) {
        DecisionResponse response = context.getResponse();
        return response != null && StringUtils.hasText(response.getMetadata().getModel()) ? response.getMetadata().getModel() : null;
    }

    // HIGH CARDINALITY

    @Override
    public KeyValues getHighCardinalityKeyValues(DecisionModelObservationContext context) {
        var keyValues = KeyValues.empty();
        keyValues = inputValue(keyValues, context);
        keyValues = requestAndResponseModels(keyValues, context);
        keyValues = outputValue(keyValues, context);
        keyValues = responseId(keyValues, context);
        keyValues = tokenCounts(keyValues, context);
        return keyValues;
    }

    /**
     * Records the requested and the answering models only when they differ, such as when the provider resolves an
     * alias, as the specification recommends.
     */
    private KeyValues requestAndResponseModels(KeyValues keyValues, DecisionModelObservationContext context) {
        String requestModel = requestedModel(context);
        String responseModel = answeringModel(context);
        if (requestModel == null || responseModel == null || requestModel.equals(responseModel)) {
            return keyValues;
        }
        return keyValues.and(SemanticConventions.DECISION_REQUEST_MODEL_NAME, requestModel,
                SemanticConventions.DECISION_RESPONSE_MODEL_NAME, responseModel);
    }

    private KeyValues tokenCounts(KeyValues keyValues, DecisionModelObservationContext context) {
        DecisionResponse response = context.getResponse();
        if (response == null) {
            return keyValues;
        }
        Usage usage = response.getMetadata().getUsage();
        if (usage instanceof EmptyUsage) {
            return keyValues;
        }
        if (usage.getPromptTokens() != null) {
            keyValues = keyValues.and(SemanticConventions.DECISION_TOKEN_COUNT_INPUT, String.valueOf(usage.getPromptTokens()));
        }
        if (usage.getCompletionTokens() != null) {
            keyValues = keyValues.and(SemanticConventions.DECISION_TOKEN_COUNT_OUTPUT, String.valueOf(usage.getCompletionTokens()));
        }
        return keyValues;
    }

    // Input

    private KeyValues inputValue(KeyValues keyValues, DecisionModelObservationContext context) {
        if (openInferenceOptions.isHideInputs() || openInferenceOptions.isHideInputText()) {
            return keyValues.and(SemanticConventions.INPUT_VALUE, OpenInferenceOptions.REDACTED_PLACEHOLDER,
                    SemanticConventions.INPUT_MIME_TYPE, MimeTypeUtils.TEXT_PLAIN_VALUE);
        }
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("input", inputContent(context.getRequest().getInstructions()));
        Map<String, Object> questions = new LinkedHashMap<>();
        context.getRequest().getQuestions().forEach((name, question) -> questions.put(name, questionValue(question)));
        input.put("questions", questions);
        return keyValues.and(SemanticConventions.INPUT_VALUE, jsonHelper.toJson(input),
                SemanticConventions.INPUT_MIME_TYPE, MimeTypeUtils.APPLICATION_JSON_VALUE);
    }

    /**
     * Converts the input the questions are about. Media is left out, so that the size of the span stays bounded.
     */
    private static Map<String, Object> inputContent(DecisionInput input) {
        return switch (input) {
            case TextInput textInput -> Map.of("text", textInput.getText());
            case FieldsInput fieldsInput -> {
                Map<String, @Nullable Object> fields = new LinkedHashMap<>();
                fieldsInput.getFields().forEach((name, value) -> fields.put(name, fieldValue(value)));
                yield Map.of("fields", fields);
            }
            case ConversationInput conversationInput -> {
                List<Map<String, String>> messages = new ArrayList<>();
                for (Message message : conversationInput.getMessages()) {
                    messages.add(Map.of("role", message.getMessageType().getValue(),
                            "content", message.getText() != null ? message.getText() : ""));
                }
                yield Map.of("messages", messages);
            }
        };
    }

    /**
     * Keeps the values JSON can carry as they are, records the text of a list of message parts, and any other value
     * as its string form.
     */
    private static @Nullable Object fieldValue(@Nullable Object value) {
        if (value == null || value instanceof CharSequence || value instanceof Number || value instanceof Boolean) {
            return value;
        }
        if (FieldsInput.isPartList(value)) {
            StringBuilder text = new StringBuilder();
            for (Object part : (List<?>) value) {
                if (part instanceof TextPart textPart) {
                    text.append(textPart.text());
                }
            }
            return text.toString();
        }
        return String.valueOf(value);
    }

    private static Map<String, Object> questionValue(DecisionQuestion question) {
        Map<String, Object> value = new LinkedHashMap<>();
        switch (question) {
            case YesNoQuestion yesNoQuestion -> {
                value.put("type", "yes_no");
                value.put("text", yesNoQuestion.getText());
                putIfPresent(value, "when_yes", yesNoQuestion.getWhenYes());
                putIfPresent(value, "when_no", yesNoQuestion.getWhenNo());
            }
            case ChoiceQuestion choiceQuestion -> {
                value.put("type", "choice");
                value.put("text", choiceQuestion.getText());
                value.put("options", choiceQuestion.getOptions());
            }
            case ScoreQuestion scoreQuestion -> {
                value.put("type", "score");
                value.put("text", scoreQuestion.getText());
                List<Map<String, String>> levels = new ArrayList<>();
                for (ScoreLevel level : scoreQuestion.getLevels()) {
                    Map<String, String> levelValue = new LinkedHashMap<>();
                    levelValue.put("label", level.getLabel());
                    putIfPresent(levelValue, "description", level.getDescription());
                    levels.add(levelValue);
                }
                value.put("levels", levels);
            }
        }
        return value;
    }

    // Output

    private KeyValues outputValue(KeyValues keyValues, DecisionModelObservationContext context) {
        if (openInferenceOptions.isHideOutputs() || openInferenceOptions.isHideOutputText()) {
            return keyValues.and(SemanticConventions.OUTPUT_VALUE, OpenInferenceOptions.REDACTED_PLACEHOLDER,
                    SemanticConventions.OUTPUT_MIME_TYPE, MimeTypeUtils.TEXT_PLAIN_VALUE);
        }
        DecisionResponse response = context.getResponse();
        if (response == null) {
            return keyValues;
        }
        Map<String, Object> answers = new LinkedHashMap<>();
        for (DecisionResult result : response.getResults()) {
            answers.put(result.getName(), answerValue(result.getOutput()));
        }
        return keyValues.and(SemanticConventions.OUTPUT_VALUE, jsonHelper.toJson(Map.of("answers", answers)),
                SemanticConventions.OUTPUT_MIME_TYPE, MimeTypeUtils.APPLICATION_JSON_VALUE);
    }

    private static Map<String, Object> answerValue(DecisionAnswer answer) {
        Map<String, Object> value = new LinkedHashMap<>();
        switch (answer) {
            case YesNoAnswer yesNoAnswer -> {
                value.put("type", "yes_no");
                value.put("probability", yesNoAnswer.getProbability());
            }
            case ChoiceAnswer choiceAnswer -> {
                value.put("type", "choice");
                value.put("value", choiceAnswer.getValue());
                value.put("probabilities", choiceAnswer.getProbabilities());
                putIfPresent(value, "confidence", choiceAnswer.getConfidence());
            }
            case ScoreAnswer scoreAnswer -> {
                value.put("type", "score");
                value.put("value", scoreAnswer.getValue());
                value.put("probabilities", scoreAnswer.getProbabilities());
                putIfPresent(value, "confidence", scoreAnswer.getConfidence());
            }
            case RefusalAnswer refusalAnswer -> {
                value.put("type", "refusal");
                putIfPresent(value, "reason", refusalAnswer.getReason());
            }
        }
        return value;
    }

    private static <V> void putIfPresent(Map<String, V> map, String key, @Nullable V value) {
        if (value != null) {
            map.put(key, value);
        }
    }

}
