package io.arconia.observation.opentelemetry.ai.shared;

import java.net.URI;
import java.util.List;
import java.util.Map;

import org.json.JSONException;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;
import org.skyscreamer.jsonassert.JSONCompareMode;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.messages.part.OpaquePayload;
import org.springframework.ai.chat.messages.part.ReasoningPart;
import org.springframework.ai.chat.messages.part.StreamingParts;
import org.springframework.ai.chat.messages.part.ToolCallPart;
import org.springframework.ai.chat.messages.part.ToolResultPart;
import org.springframework.ai.chat.messages.part.UnknownPart;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.content.Media;
import org.springframework.ai.image.ImageMessage;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.util.JsonHelper;
import org.springframework.boot.test.json.BasicJsonTester;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link GenAiContent}.
 */
class GenAiContentTests {

    private static final JsonHelper jsonHelper = new JsonHelper();

    // fromMessages

    @Test
    void fromUserTextShouldConvertToUserMessage() throws JSONException {
        String json = jsonHelper.toJson(GenAiContent.fromUserText("Welcome to Arconia"));

        JSONAssert.assertEquals("""
                [{"role": "user", "parts": [{"type": "text", "content": "Welcome to Arconia"}]}]
                """, json, JSONCompareMode.STRICT);
    }

    @Test
    void fromAssistantTextShouldConvertToAssistantMessage() throws JSONException {
        String json = jsonHelper.toJson(GenAiContent.fromAssistantText("Welcome to Arconia"));

        JSONAssert.assertEquals("""
                [{"role": "assistant", "parts": [{"type": "text", "content": "Welcome to Arconia"}], "finish_reason": "stop"}]
                """, json, JSONCompareMode.STRICT);
    }

    @Test
    void fromMessagesShouldConvertTextMessages() throws JSONException {
        List<Message> messages = List.of(
                new SystemMessage("You are a helpful assistant"),
                new UserMessage("Tell me a joke")
        );

        var result = GenAiContent.fromMessages(messages);

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {"role": "system", "parts": [{"type": "text", "content": "You are a helpful assistant"}]},
                  {"role": "user", "parts": [{"type": "text", "content": "Tell me a joke"}]}
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromMessagesShouldConvertAssistantWithToolCalls() throws JSONException {
        AssistantMessage assistantMessage = AssistantMessage.builder()
                .content("I'll check the weather")
                .toolCalls(List.of(
                        new AssistantMessage.ToolCall("call_1", "function", "get_weather", "{\"location\":\"Paris\"}")
                ))
                .build();

        var result = GenAiContent.fromMessages(List.of(assistantMessage));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {
                    "role": "assistant",
                    "parts": [
                      {"type": "text", "content": "I'll check the weather"},
                      {"type": "tool_call", "id": "call_1", "name": "get_weather", "arguments": {"location": "Paris"}}
                    ]
                  }
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromMessagesShouldHandleNullJsonArguments() throws JSONException {
        AssistantMessage assistantMessage = AssistantMessage.builder()
                .content("calling tool")
                .toolCalls(List.of(
                        new AssistantMessage.ToolCall("call_1", "function", "get_weather", "null")
                ))
                .build();

        var result = GenAiContent.fromMessages(List.of(assistantMessage));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {
                    "role": "assistant",
                    "parts": [
                      {"type": "text", "content": "calling tool"},
                      {"type": "tool_call", "id": "call_1", "name": "get_weather", "arguments": {}}
                    ]
                  }
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromMessagesShouldConvertToolResponseMessages() throws JSONException {
        ToolResponseMessage toolResponse = ToolResponseMessage.builder()
                .responses(List.of(
                        new ToolResponseMessage.ToolResponse("call_1", "get_weather", "rainy, 57°F")
                ))
                .build();

        var result = GenAiContent.fromMessages(List.of(toolResponse));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {
                    "role": "tool",
                    "parts": [
                      {"type": "tool_call_response", "id": "call_1", "response": "rainy, 57°F"}
                    ]
                  }
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromMessagesShouldConvertToolResultWithoutTextToEmptyResponse() {
        // A result with no text, such as one with media only, has no response data.
        ToolResponseMessage toolResponse = ToolResponseMessage.builder()
                .result(new ToolResultPart("call_1", "get_chart", List.of(), false, null, Map.of()))
                .build();

        var result = GenAiContent.fromMessages(List.of(toolResponse));

        assertThat(new BasicJsonTester(getClass()).from(jsonHelper.toJson(result))).isStrictlyEqualToJson("""
                [
                  {
                    "role": "tool",
                    "parts": [
                      {"type": "tool_call_response", "id": "call_1", "response": ""}
                    ]
                  }
                ]""");
    }

    @Test
    void fromMessagesShouldConvertMultimodalWithUri() throws JSONException {
        UserMessage userMessage = UserMessage.builder()
                .text("What's in this image?")
                .media(Media.builder()
                        .mimeType(Media.Format.IMAGE_PNG)
                        .data(URI.create("https://example.com/image.png"))
                        .build())
                .build();

        var result = GenAiContent.fromMessages(List.of(userMessage));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {
                    "role": "user",
                    "parts": [
                      {"type": "text", "content": "What's in this image?"},
                      {"type": "uri", "modality": "image", "mime_type": "image/png", "uri": "https://example.com/image.png"}
                    ]
                  }
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromMessagesShouldConvertMultimodalWithBlob() throws JSONException {
        byte[] imageBytes = new byte[] { 1, 2, 3, 4 };
        UserMessage userMessage = UserMessage.builder()
                .text("Describe this")
                .media(Media.builder()
                        .mimeType(Media.Format.IMAGE_PNG)
                        .data(imageBytes)
                        .build())
                .build();

        var result = GenAiContent.fromMessages(List.of(userMessage));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {
                    "role": "user",
                    "parts": [
                      {"type": "text", "content": "Describe this"},
                      {"type": "blob", "modality": "image", "mime_type": "image/png", "content": "AQIDBA=="}
                    ]
                  }
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromMessagesShouldRecordBase64DataUriAsBlob() throws JSONException {
        UserMessage userMessage = UserMessage.builder()
                .text("Describe this")
                .media(Media.builder()
                        .mimeType(Media.Format.IMAGE_PNG)
                        .data("data:image/png;base64,AQIDBA==")
                        .build())
                .build();

        var result = GenAiContent.fromMessages(List.of(userMessage));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {
                    "role": "user",
                    "parts": [
                      {"type": "text", "content": "Describe this"},
                      {"type": "blob", "modality": "image", "mime_type": "image/png", "content": "AQIDBA=="}
                    ]
                  }
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromMessagesShouldLeaveOutBase64DataUriAboveMaxLength() {
        UserMessage userMessage = UserMessage.builder()
                .text("Describe this")
                .media(Media.builder()
                        .mimeType(Media.Format.IMAGE_PNG)
                        .data("data:image/png;base64," + "A".repeat(GenAiContent.BLOB_CONTENT_MAX_LENGTH + 1))
                        .build())
                .build();

        var result = GenAiContent.fromMessages(List.of(userMessage));

        assertThat(result.getFirst().parts()).containsExactly(new GenAiContent.TextPart("Describe this"));
    }

    @Test
    void fromMessagesShouldRecordPlainBase64AsBlob() {
        // Spring AI also accepts the media data as plain base64, as Ollama expects it.
        UserMessage userMessage = UserMessage.builder()
                .text("Describe this")
                .media(Media.builder()
                        .mimeType(Media.Format.IMAGE_PNG)
                        .data("AQIDBA==")
                        .build())
                .build();

        var result = GenAiContent.fromMessages(List.of(userMessage));

        assertThat(result.getFirst().parts().get(1))
                .isEqualTo(new GenAiContent.BlobPart("image", "image/png", "AQIDBA=="));
    }

    @Test
    void fromMessagesShouldLeaveOutPlainBase64AboveMaxLength() {
        UserMessage userMessage = UserMessage.builder()
                .text("Describe this")
                .media(Media.builder()
                        .mimeType(Media.Format.IMAGE_PNG)
                        .data("A".repeat(GenAiContent.BLOB_CONTENT_MAX_LENGTH + 1))
                        .build())
                .build();

        var result = GenAiContent.fromMessages(List.of(userMessage));

        assertThat(result.getFirst().parts()).containsExactly(new GenAiContent.TextPart("Describe this"));
    }

    @Test
    void fromMessagesShouldLeaveOutBlobAboveMaxLength() throws JSONException {
        byte[] imageBytes = new byte[GenAiContent.BLOB_CONTENT_MAX_LENGTH];
        UserMessage userMessage = UserMessage.builder()
                .text("Describe this")
                .media(Media.builder()
                        .mimeType(Media.Format.IMAGE_PNG)
                        .data(imageBytes)
                        .build())
                .build();

        var result = GenAiContent.fromMessages(List.of(userMessage));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {
                    "role": "user",
                    "parts": [
                      {"type": "text", "content": "Describe this"}
                    ]
                  }
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromMessagesShouldKeepBlobContentUpToMaxLength() {
        byte[] imageBytes = new byte[GenAiContent.BLOB_CONTENT_MAX_LENGTH / 4 * 3];
        UserMessage userMessage = UserMessage.builder()
                .text("Describe this")
                .media(Media.builder()
                        .mimeType(Media.Format.IMAGE_PNG)
                        .data(imageBytes)
                        .build())
                .build();

        var result = GenAiContent.fromMessages(List.of(userMessage));

        assertThat(result.getFirst().parts().get(1)).isInstanceOfSatisfying(GenAiContent.BlobPart.class, part ->
                assertThat(part.content()).hasSize(GenAiContent.BLOB_CONTENT_MAX_LENGTH));
    }

    @Test
    void fromMessagesShouldReturnEmptyForEmptyList() {
        var result = GenAiContent.fromMessages(List.of());
        assertThat(result).isEmpty();
    }

    // fromGenerations

    @Test
    void fromGenerationsShouldConvertToolCallOutput() throws JSONException {
        AssistantMessage assistantMessage = AssistantMessage.builder()
                .toolCalls(List.of(
                        new AssistantMessage.ToolCall("call_1", "function", "get_weather", "{\"location\":\"Paris\"}")
                ))
                .build();
        Generation generation = new Generation(
                assistantMessage,
                ChatGenerationMetadata.builder().finishReason("tool_call").build()
        );

        var result = GenAiContent.fromGenerations(List.of(generation));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {
                    "role": "assistant",
                    "parts": [
                      {"type": "tool_call", "id": "call_1", "name": "get_weather", "arguments": {"location": "Paris"}}
                    ],
                    "finish_reason": "tool_call"
                  }
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromGenerationsShouldInferStopWhenFinishReasonMissing() throws JSONException {
        Generation generation = new Generation(
                AssistantMessage.builder().content("Hello").build()
        );

        var result = GenAiContent.fromGenerations(List.of(generation));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {
                    "role": "assistant",
                    "parts": [{"type": "text", "content": "Hello"}],
                    "finish_reason": "stop"
                  }
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromGenerationsShouldInferToolCallWhenFinishReasonMissing() throws JSONException {
        Generation generation = new Generation(AssistantMessage.builder()
                .toolCalls(List.of(new AssistantMessage.ToolCall("call_1", "function", "get_weather", "{}")))
                .build());

        var result = GenAiContent.fromGenerations(List.of(generation));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {
                    "role": "assistant",
                    "parts": [{"type": "tool_call", "id": "call_1", "name": "get_weather", "arguments": {}}],
                    "finish_reason": "tool_call"
                  }
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromGenerationsShouldNormalizeFinishReason() throws JSONException {
        Generation generation = new Generation(
                AssistantMessage.builder().content("Hello").build(),
                ChatGenerationMetadata.builder().finishReason("STOP").build()
        );

        var result = GenAiContent.fromGenerations(List.of(generation));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {
                    "role": "assistant",
                    "parts": [{"type": "text", "content": "Hello"}],
                    "finish_reason": "stop"
                  }
                ]""", json, JSONCompareMode.STRICT);
    }

    @Test
    void fromGenerationsShouldConvertMultipleChoices() throws JSONException {
        Generation gen1 = new Generation(
                AssistantMessage.builder().content("Answer 1").build(),
                ChatGenerationMetadata.builder().finishReason("stop").build()
        );
        Generation gen2 = new Generation(
                AssistantMessage.builder().content("Answer 2").build(),
                ChatGenerationMetadata.builder().finishReason("stop").build()
        );

        var result = GenAiContent.fromGenerations(List.of(gen1, gen2));

        String json = jsonHelper.toJson(result);
        JSONAssert.assertEquals("""
                [
                  {"role": "assistant", "parts": [{"type": "text", "content": "Answer 1"}], "finish_reason": "stop"},
                  {"role": "assistant", "parts": [{"type": "text", "content": "Answer 2"}], "finish_reason": "stop"}
                ]""", json, JSONCompareMode.STRICT);
    }


    // Message parts

    @Test
    void fromGenerationsShouldRecordReasoningTextAndToolCallsInPartOrder() throws JSONException {
        AssistantMessage assistantMessage = AssistantMessage.builder()
                .parts(List.of(
                        ReasoningPart.of("The user wants the weather in Paris."),
                        org.springframework.ai.chat.messages.part.TextPart.of("Let me check."),
                        ToolCallPart.of(new AssistantMessage.ToolCall("call_1", "function", "get_weather", "{\"location\":\"Paris\"}"))))
                .build();

        var result = GenAiContent.fromGenerations(List.of(new Generation(assistantMessage)));

        JSONAssert.assertEquals("""
                [{"role": "assistant", "finish_reason": "tool_call", "parts": [
                  {"type": "reasoning", "content": "The user wants the weather in Paris."},
                  {"type": "text", "content": "Let me check."},
                  {"type": "tool_call", "id": "call_1", "name": "get_weather", "arguments": {"location": "Paris"}}
                ]}]""", jsonHelper.toJson(result), JSONCompareMode.STRICT);
    }

    @Test
    void fromGenerationsShouldRecordReasoningSummaryWithoutText() throws JSONException {
        AssistantMessage assistantMessage = AssistantMessage.builder()
                .parts(List.of(
                        new ReasoningPart(null, "Looked up the capital.", null, Map.of()),
                        org.springframework.ai.chat.messages.part.TextPart.of("Paris.")))
                .build();

        var result = GenAiContent.fromGenerations(List.of(new Generation(assistantMessage)));

        JSONAssert.assertEquals("""
                [{"role": "assistant", "finish_reason": "stop", "parts": [
                  {"type": "reasoning", "content": "Looked up the capital."},
                  {"type": "text", "content": "Paris."}
                ]}]""", jsonHelper.toJson(result), JSONCompareMode.STRICT);
    }

    @Test
    void fromGenerationsShouldLeaveOutEncryptedReasoning() throws JSONException {
        AssistantMessage assistantMessage = AssistantMessage.builder()
                .parts(List.of(
                        new ReasoningPart(null, null, new OpaquePayload("openai", "encrypted_content", "gAAAA"), Map.of()),
                        org.springframework.ai.chat.messages.part.TextPart.of("Paris.")))
                .build();

        var result = GenAiContent.fromGenerations(List.of(new Generation(assistantMessage)));

        JSONAssert.assertEquals("""
                [{"role": "assistant", "finish_reason": "stop", "parts": [{"type": "text", "content": "Paris."}]}]""",
                jsonHelper.toJson(result), JSONCompareMode.STRICT);
    }

    @Test
    void fromGenerationsShouldSkipStreamedToolCallDeltasAndUnknownParts() throws JSONException {
        AssistantMessage assistantMessage = AssistantMessage.builder()
                .parts(List.of(
                        org.springframework.ai.chat.messages.part.TextPart.of("Searching."),
                        StreamingParts.partial(ToolCallPart.of(new AssistantMessage.ToolCall("call_1", "function", "search", "{\"q\":")), 1),
                        new UnknownPart("openai", "web_search_call", "{}", null, Map.of())))
                .build();

        var result = GenAiContent.fromGenerations(List.of(new Generation(assistantMessage)));

        JSONAssert.assertEquals("""
                [{"role": "assistant", "finish_reason": "stop", "parts": [{"type": "text", "content": "Searching."}]}]""",
                jsonHelper.toJson(result), JSONCompareMode.STRICT);
    }

    @Test
    void fromMessagesShouldRecordReasoningOfPreviousTurnsAndToolResults() throws JSONException {
        AssistantMessage assistantMessage = AssistantMessage.builder()
                .parts(List.of(
                        ReasoningPart.of("I need the weather."),
                        ToolCallPart.of(new AssistantMessage.ToolCall("call_1", "function", "get_weather", "{}"))))
                .build();
        ToolResponseMessage toolResponseMessage = ToolResponseMessage.builder()
                .result(new ToolResultPart("call_1", "get_weather",
                        List.of(org.springframework.ai.chat.messages.part.TextPart.of("Sunny")), false, null, Map.of()))
                .build();

        var result = GenAiContent.fromMessages(List.of(assistantMessage, toolResponseMessage));

        JSONAssert.assertEquals("""
                [
                  {"role": "assistant", "parts": [
                    {"type": "reasoning", "content": "I need the weather."},
                    {"type": "tool_call", "id": "call_1", "name": "get_weather", "arguments": {}}
                  ]},
                  {"role": "tool", "parts": [{"type": "tool_call_response", "id": "call_1", "response": "Sunny"}]}
                ]""", jsonHelper.toJson(result), JSONCompareMode.STRICT);
    }

    // fromImageMessages

    @Test
    void fromImageMessagesShouldConvertTextAndMedia() throws JSONException {
        ImageMessage message = new ImageMessage("Make the sky purple", null,
                List.of(Media.builder().mimeType(Media.Format.IMAGE_PNG).data(URI.create("https://example.com/photo.png")).build()),
                Map.of());

        String json = jsonHelper.toJson(GenAiContent.fromImageMessages(List.of(message)));

        JSONAssert.assertEquals("""
                [{"role": "user", "parts": [
                  {"type": "text", "content": "Make the sky purple"},
                  {"type": "uri", "modality": "image", "mime_type": "image/png", "uri": "https://example.com/photo.png"}
                ]}]""", json, JSONCompareMode.STRICT);
    }

    // reasoningText

    @Test
    void reasoningTextShouldPreferTextOverSummary() {
        assertThat(GenAiContent.reasoningText(new ReasoningPart("Full", "Short", null, Map.of()))).isEqualTo("Full");
        assertThat(GenAiContent.reasoningText(new ReasoningPart(" ", "Short", null, Map.of()))).isEqualTo("Short");
        assertThat(GenAiContent.reasoningText(new ReasoningPart(null, null, null, Map.of()))).isNull();
    }

    @Nested
    class MalformedContent {

        @Test
        void fromMessagesShouldKeepTruncatedArgumentsAsString() throws JSONException {
            AssistantMessage assistantMessage = AssistantMessage.builder()
                    .toolCalls(List.of(
                            new AssistantMessage.ToolCall("call_1", "function", "get_weather", "{\"location\":\"Par")
                    ))
                    .build();

            var result = GenAiContent.fromMessages(List.of(assistantMessage));

            String json = jsonHelper.toJson(result);
            JSONAssert.assertEquals("""
                    [
                      {
                        "role": "assistant",
                        "parts": [
                          {"type": "tool_call", "id": "call_1", "name": "get_weather", "arguments": "{\\"location\\":\\"Par"}
                        ]
                      }
                    ]""", json, JSONCompareMode.STRICT);
        }

        @Test
        void fromGenerationsShouldKeepNonObjectArgumentsAsJson() throws JSONException {
            Generation generation = new Generation(AssistantMessage.builder()
                    .toolCalls(List.of(
                            new AssistantMessage.ToolCall("call_1", "function", "get_weather", "[\"Paris\", \"Rome\"]")
                    ))
                    .build());

            var result = GenAiContent.fromGenerations(List.of(generation));

            String json = jsonHelper.toJson(result);
            JSONAssert.assertEquals("""
                    [
                      {
                        "role": "assistant",
                        "parts": [
                          {"type": "tool_call", "id": "call_1", "name": "get_weather", "arguments": ["Paris", "Rome"]}
                        ],
                        "finish_reason": "tool_call"
                      }
                    ]""", json, JSONCompareMode.STRICT);
        }

        @Test
        void toolDefinitionsShouldKeepInvalidSchemaAsString() throws JSONException {
            ToolDefinition weatherTool = ToolDefinition.builder()
                    .name("get_weather")
                    .description("Get weather")
                    .inputSchema("location: string")
                    .build();
            ToolCallingChatOptions options = ToolCallingChatOptions.builder()
                    .toolCallbacks(new TestToolCallback(weatherTool))
                    .build();

            var result = GenAiContent.toolDefinitions(options);

            String json = jsonHelper.toJson(result);
            JSONAssert.assertEquals("""
                    [{"type": "function", "name": "get_weather", "description": "Get weather", "parameters": "location: string"}]""",
                    json, JSONCompareMode.STRICT);
        }

    }

    private static final class TestToolCallback implements ToolCallback {

        private final ToolDefinition toolDefinition;

        private TestToolCallback(ToolDefinition toolDefinition) {
            this.toolDefinition = toolDefinition;
        }

        @Override
        public ToolDefinition getToolDefinition() {
            return toolDefinition;
        }

        @Override
        public String call(String toolInput) {
            return "";
        }

    }

}
