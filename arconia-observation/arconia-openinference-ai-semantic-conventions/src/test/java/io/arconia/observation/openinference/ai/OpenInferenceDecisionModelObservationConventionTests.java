package io.arconia.observation.openinference.ai;

import java.util.List;
import java.util.Map;

import com.arize.semconv.trace.SemanticConventions;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.decision.DecisionOptions;
import org.springframework.ai.decision.DecisionPrompt;
import org.springframework.ai.decision.DecisionResponse;
import org.springframework.ai.decision.DecisionResponseMetadata;
import org.springframework.ai.decision.answer.ChoiceAnswer;
import org.springframework.ai.decision.answer.RefusalAnswer;
import org.springframework.ai.decision.answer.YesNoAnswer;
import org.springframework.ai.decision.observation.DecisionModelObservationContext;
import org.springframework.ai.decision.question.ChoiceQuestion;
import org.springframework.ai.decision.question.ScoreQuestion;
import org.springframework.ai.decision.question.YesNoQuestion;
import org.springframework.ai.observation.conventions.AiProvider;
import org.springframework.boot.test.json.BasicJsonTester;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenInferenceDecisionModelObservationConvention}.
 */
class OpenInferenceDecisionModelObservationConventionTests {

    private final BasicJsonTester json = new BasicJsonTester(getClass());

    private final OpenInferenceOptions openInferenceOptions = new OpenInferenceOptions();

    private final OpenInferenceDecisionModelObservationConvention convention =
            new OpenInferenceDecisionModelObservationConvention(openInferenceOptions);

    @Test
    void shouldHaveDecisionSpanKindAndModel() {
        DecisionModelObservationContext context = createContext(AiProvider.OPENAI, "gpt-5-mini");
        context.setResponse(createResponse(context, "gpt-5-mini", new DefaultUsage(50, 1, 51)));

        assertThat(convention.getLowCardinalityKeyValues(context)).containsExactlyInAnyOrder(
                KeyValue.of(SemanticConventions.OPENINFERENCE_SPAN_KIND, "DECISION"),
                KeyValue.of(SemanticConventions.DECISION_SYSTEM, "openai"),
                KeyValue.of(SemanticConventions.DECISION_PROVIDER, "openai"),
                KeyValue.of(SemanticConventions.DECISION_MODEL_NAME, "gpt-5-mini"));
    }

    @Test
    void shouldRecordSystemOneAndOllamaAsTypeSafeSystem() {
        assertThat(convention.getLowCardinalityKeyValues(createContext(AiProvider.SYSTEMONE, "jev-latest"))).contains(
                KeyValue.of(SemanticConventions.DECISION_SYSTEM, "typesafe"),
                KeyValue.of(SemanticConventions.DECISION_PROVIDER, "typesafe"));
        assertThat(convention.getLowCardinalityKeyValues(createContext(AiProvider.OLLAMA, "d1-omni:600m"))).contains(
                KeyValue.of(SemanticConventions.DECISION_SYSTEM, "typesafe"),
                KeyValue.of(SemanticConventions.DECISION_PROVIDER, "ollama"));
    }

    @Test
    void shouldPreferAnsweringModelAndRecordBothWhenTheyDiffer() {
        DecisionModelObservationContext context = createContext(AiProvider.SYSTEMONE, "jev-latest");
        context.setResponse(createResponse(context, "jev-1.13.0", new DefaultUsage(50, 1, 51)));

        assertThat(convention.getLowCardinalityKeyValues(context))
                .contains(KeyValue.of(SemanticConventions.DECISION_MODEL_NAME, "jev-1.13.0"));
        assertThat(convention.getHighCardinalityKeyValues(context)).contains(
                KeyValue.of(SemanticConventions.DECISION_REQUEST_MODEL_NAME, "jev-latest"),
                KeyValue.of(SemanticConventions.DECISION_RESPONSE_MODEL_NAME, "jev-1.13.0"));
    }

    @Test
    void shouldNotRecordRequestAndResponseModelsWhenEqual() {
        DecisionModelObservationContext context = createContext(AiProvider.OPENAI, "gpt-5-mini");
        context.setResponse(createResponse(context, "gpt-5-mini", new DefaultUsage(50, 1, 51)));

        assertThat(convention.getHighCardinalityKeyValues(context)).extracting(KeyValue::getKey)
                .doesNotContain(SemanticConventions.DECISION_REQUEST_MODEL_NAME, SemanticConventions.DECISION_RESPONSE_MODEL_NAME);
    }

    @Test
    void shouldRecordTokenCountsWithoutTotalAndWithoutLlmAttributes() {
        DecisionModelObservationContext context = createContext(AiProvider.OPENAI, "gpt-5-mini");
        context.setResponse(createResponse(context, "gpt-5-mini", new DefaultUsage(50, 1, 51)));

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(
                KeyValue.of(SemanticConventions.DECISION_TOKEN_COUNT_INPUT, "50"),
                KeyValue.of(SemanticConventions.DECISION_TOKEN_COUNT_OUTPUT, "1"));
        assertThat(keyValues.and(convention.getLowCardinalityKeyValues(context))).extracting(KeyValue::getKey)
                .noneMatch(key -> key.startsWith("llm.") || key.startsWith("gen_ai.usage."));
    }

    @Test
    void shouldNotRecordTokenCountsWhenNotReported() {
        DecisionModelObservationContext context = createContext(AiProvider.OPENAI, "gpt-5-mini");
        context.setResponse(createResponse(context, "gpt-5-mini", new EmptyUsage()));

        assertThat(convention.getHighCardinalityKeyValues(context)).extracting(KeyValue::getKey)
                .doesNotContain(SemanticConventions.DECISION_TOKEN_COUNT_INPUT, SemanticConventions.DECISION_TOKEN_COUNT_OUTPUT);
    }

    @Test
    void shouldRecordInputAndQuestionsAsJson() {
        DecisionModelObservationContext context = createContext(AiProvider.OPENAI, "gpt-5-mini");

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(KeyValue.of(SemanticConventions.INPUT_MIME_TYPE, "application/json"));
        assertThat(json.from(keyValue(keyValues, SemanticConventions.INPUT_VALUE))).isStrictlyEqualToJson("""
                {
                  "input": {"text": "Win a free cruise, click here!"},
                  "questions": {
                    "spam": {"type": "yes_no", "text": "Is this message spam?"},
                    "topic": {"type": "choice", "text": "What is it about?", "options": {"travel": null, "finance": null}},
                    "urgency": {"type": "score", "text": "How urgent is it?", "levels": [{"label": "low"}, {"label": "high"}]}
                  }
                }
                """);
    }

    @Test
    void shouldRecordConversationInput() {
        DecisionPrompt prompt = DecisionPrompt.builder()
                .conversation(List.of(new UserMessage("Refund please"), new AssistantMessage("Sure")))
                .question("resolved", YesNoQuestion.of("Was the issue resolved?"))
                .build();
        DecisionModelObservationContext context = DecisionModelObservationContext.builder()
                .decisionPrompt(prompt)
                .provider(AiProvider.OPENAI.value())
                .build();

        assertThat(json.from(keyValue(convention.getHighCardinalityKeyValues(context), SemanticConventions.INPUT_VALUE)))
                .extractingJsonPathArrayValue("$.input.messages")
                .containsExactly(Map.of("role", "user", "content", "Refund please"),
                        Map.of("role", "assistant", "content", "Sure"));
    }

    @Test
    void shouldRecordAnswersAsJson() {
        DecisionModelObservationContext context = createContext(AiProvider.OPENAI, "gpt-5-mini");
        context.setResponse(createResponse(context, "gpt-5-mini", new DefaultUsage(50, 1, 51)));

        KeyValues keyValues = convention.getHighCardinalityKeyValues(context);
        assertThat(keyValues).contains(KeyValue.of(SemanticConventions.OUTPUT_MIME_TYPE, "application/json"));
        assertThat(json.from(keyValue(keyValues, SemanticConventions.OUTPUT_VALUE))).isStrictlyEqualToJson("""
                {
                  "answers": {
                    "spam": {"type": "yes_no", "probability": 0.97},
                    "topic": {"type": "choice", "value": "travel", "probabilities": {"travel": 0.8, "finance": 0.2}},
                    "urgency": {"type": "refusal", "reason": "Not enough context"}
                  }
                }
                """);
    }

    @Test
    void shouldRedactInputAndOutput() {
        openInferenceOptions.setHideInputs(true);
        openInferenceOptions.setHideOutputText(true);
        DecisionModelObservationContext context = createContext(AiProvider.OPENAI, "gpt-5-mini");
        context.setResponse(createResponse(context, "gpt-5-mini", new DefaultUsage(50, 1, 51)));

        assertThat(convention.getHighCardinalityKeyValues(context)).contains(
                KeyValue.of(SemanticConventions.INPUT_VALUE, OpenInferenceOptions.REDACTED_PLACEHOLDER),
                KeyValue.of(SemanticConventions.OUTPUT_VALUE, OpenInferenceOptions.REDACTED_PLACEHOLDER));
    }

    // Helpers

    private static DecisionModelObservationContext createContext(AiProvider provider, @Nullable String model) {
        DecisionPrompt prompt = DecisionPrompt.builder()
                .text("Win a free cruise, click here!")
                .question("spam", YesNoQuestion.of("Is this message spam?"))
                .question("topic", ChoiceQuestion.of("What is it about?", "travel", "finance"))
                .question("urgency", ScoreQuestion.of("How urgent is it?", "low", "high"))
                .options(DecisionOptions.builder().model(model).build())
                .build();
        return DecisionModelObservationContext.builder()
                .decisionPrompt(prompt)
                .provider(provider.value())
                .build();
    }

    private static DecisionResponse createResponse(DecisionModelObservationContext context, String model, Usage usage) {
        return DecisionResponse.builder(context.getRequest())
                .answer("spam", YesNoAnswer.builder().probability(0.97).build())
                .answer("topic", ChoiceAnswer.builder().value("travel").probabilities(Map.of("travel", 0.8, "finance", 0.2)).build())
                .answer("urgency", RefusalAnswer.builder().reason("Not enough context").build())
                .metadata(DecisionResponseMetadata.builder().id("resp-1").model(model).usage(usage).build())
                .build();
    }

    private static String keyValue(KeyValues keyValues, String key) {
        return keyValues.stream()
                .filter(keyValue -> keyValue.getKey().equals(key))
                .map(KeyValue::getValue)
                .findFirst()
                .orElseThrow();
    }

}
