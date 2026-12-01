package io.arconia.observation.ai.provider;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.responses.OpenAiResponsesChatOptions;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link OpenAiProviderOptions}.
 */
class OpenAiProviderOptionsTests {

    @Test
    void shouldReadChatCompletionsOptions() {
        OpenAiChatOptions options = OpenAiChatOptions.builder().serviceTier("flex").build();

        assertThat(OpenAiProviderOptions.apiType(options)).isEqualTo(OpenAiProviderOptions.CHAT_COMPLETIONS);
        assertThat(OpenAiProviderOptions.serviceTier(options)).isEqualTo("flex");
    }

    @Test
    void shouldReadResponsesOptions() {
        OpenAiResponsesChatOptions options = OpenAiResponsesChatOptions.builder().serviceTier("priority").build();

        assertThat(OpenAiProviderOptions.apiType(options)).isEqualTo(OpenAiProviderOptions.RESPONSES);
        assertThat(OpenAiProviderOptions.serviceTier(options)).isEqualTo("priority");
    }

    @Test
    void shouldNotReadServiceTierWhenNotRequested() {
        assertThat(OpenAiProviderOptions.serviceTier(OpenAiChatOptions.builder().build())).isNull();
    }

    @Test
    void shouldReadNothingFromOtherOptions() {
        ChatOptions options = ChatOptions.builder().model("model").build();

        assertThat(OpenAiProviderOptions.apiType(options)).isNull();
        assertThat(OpenAiProviderOptions.serviceTier(options)).isNull();
    }

    @Test
    void shouldReadNothingWithoutOptions() {
        assertThat(OpenAiProviderOptions.apiType(null)).isNull();
        assertThat(OpenAiProviderOptions.serviceTier(null)).isNull();
    }

}
