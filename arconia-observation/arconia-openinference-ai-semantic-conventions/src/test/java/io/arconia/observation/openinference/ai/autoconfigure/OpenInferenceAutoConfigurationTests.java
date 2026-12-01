package io.arconia.observation.openinference.ai.autoconfigure;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.observation.ChatClientObservationConvention;
import org.springframework.ai.chat.observation.ChatModelObservationConvention;
import org.springframework.ai.embedding.observation.EmbeddingModelObservationConvention;
import org.springframework.ai.model.observation.ModelObservationContext;
import org.springframework.ai.tool.observation.ToolCallingObservationConvention;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.arconia.observation.ai.AiObservationConventionsProvider;
import io.arconia.observation.openinference.ai.OpenInferenceChatClientObservationConvention;
import io.arconia.observation.openinference.ai.OpenInferenceChatModelObservationConvention;
import io.arconia.observation.openinference.ai.OpenInferenceChatModelObservationHandler;
import io.arconia.observation.openinference.ai.OpenInferenceConversationIdObservationHandler;
import io.arconia.observation.openinference.ai.OpenInferenceDecisionModelObservationConvention;
import io.arconia.observation.openinference.ai.OpenInferenceEmbeddingModelObservationConvention;
import io.arconia.observation.openinference.ai.OpenInferenceToolCallingObservationConvention;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * Unit tests for {@link OpenInferenceAutoConfiguration}.
 */
class OpenInferenceAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenInferenceAutoConfiguration.class));

    @Test
    void autoActivatesWhenOnClasspath() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(AiObservationConventionsProvider.class);
            assertThat(context.getBean(AiObservationConventionsProvider.class).name()).isEqualTo("openinference");

            assertThat(context).hasSingleBean(OpenInferenceChatModelObservationConvention.class);
            assertThat(context).hasSingleBean(OpenInferenceEmbeddingModelObservationConvention.class);
            assertThat(context).hasSingleBean(OpenInferenceDecisionModelObservationConvention.class);
            assertThat(context).hasSingleBean(OpenInferenceToolCallingObservationConvention.class);
            assertThat(context).hasSingleBean(OpenInferenceChatModelObservationHandler.class);
        });
    }

    @Test
    void doesNotRegisterObservationHandlerWhenOtelBridgeNotOnClasspath() {
        contextRunner.withClassLoader(new FilteredClassLoader("io.micrometer.tracing.otel.bridge.OtelSpan"))
                .run(context -> {
                    assertThat(context).hasSingleBean(OpenInferenceChatModelObservationConvention.class);
                    assertThat(context).doesNotHaveBean(OpenInferenceChatModelObservationHandler.class);
                });
    }

    @Test
    void doesNotActivateWhenDisabled() {
        contextRunner
                .withPropertyValues("arconia.observations.conventions.openinference.ai.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(AiObservationConventionsProvider.class);
                    assertThat(context).doesNotHaveBean(OpenInferenceChatModelObservationConvention.class);
                    assertThat(context).doesNotHaveBean(OpenInferenceEmbeddingModelObservationConvention.class);
                    assertThat(context).doesNotHaveBean(OpenInferenceToolCallingObservationConvention.class);
                });
    }

    @Test
    void doesNotActivateWhenModelObservationContextClassMissing() {
        contextRunner.withClassLoader(new FilteredClassLoader(ModelObservationContext.class))
                .run(context -> {
                    assertThat(context).doesNotHaveBean(AiObservationConventionsProvider.class);
                    assertThat(context).doesNotHaveBean(OpenInferenceChatModelObservationConvention.class);
                    assertThat(context).doesNotHaveBean(OpenInferenceEmbeddingModelObservationConvention.class);
                    assertThat(context).doesNotHaveBean(OpenInferenceToolCallingObservationConvention.class);
                });
    }

    @Test
    void customChatModelObservationConventionTakesPrecedence() {
        contextRunner
            .withUserConfiguration(CustomChatModelObservationConventionConfiguration.class)
            .run(context -> {
                assertThat(context).hasSingleBean(ChatModelObservationConvention.class);
                assertThat(context.getBean(ChatModelObservationConvention.class))
                    .isSameAs(context.getBean(CustomChatModelObservationConventionConfiguration.class)
                            .customChatModelObservationConvention());
            });
    }

    @Test
    void customEmbeddingModelObservationConventionTakesPrecedence() {
        contextRunner
            .withUserConfiguration(CustomEmbeddingModelObservationConventionConfiguration.class)
            .run(context -> {
                assertThat(context).hasSingleBean(EmbeddingModelObservationConvention.class);
                assertThat(context.getBean(EmbeddingModelObservationConvention.class))
                    .isSameAs(context.getBean(CustomEmbeddingModelObservationConventionConfiguration.class)
                            .customEmbeddingModelObservationConvention());
            });
    }

    @Test
    void customToolCallingObservationConventionTakesPrecedence() {
        contextRunner
            .withUserConfiguration(CustomToolCallingObservationConventionConfiguration.class)
            .run(context -> {
                assertThat(context).hasSingleBean(ToolCallingObservationConvention.class);
                assertThat(context.getBean(ToolCallingObservationConvention.class))
                    .isSameAs(context.getBean(CustomToolCallingObservationConventionConfiguration.class)
                            .customToolCallingObservationConvention());
            });
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomChatModelObservationConventionConfiguration {

        private final ChatModelObservationConvention customChatModelObservationConvention = mock(ChatModelObservationConvention.class);

        @Bean
        ChatModelObservationConvention customChatModelObservationConvention() {
            return customChatModelObservationConvention;
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class CustomEmbeddingModelObservationConventionConfiguration {

        private final EmbeddingModelObservationConvention customEmbeddingModelObservationConvention = mock(EmbeddingModelObservationConvention.class);

        @Bean
        EmbeddingModelObservationConvention customEmbeddingModelObservationConvention() {
            return customEmbeddingModelObservationConvention;
        }

    }

    @Configuration(proxyBeanMethods = false)
    static class CustomToolCallingObservationConventionConfiguration {

        private final ToolCallingObservationConvention customToolCallingObservationConvention = mock(ToolCallingObservationConvention.class);

        @Bean
        ToolCallingObservationConvention customToolCallingObservationConvention() {
            return customToolCallingObservationConvention;
        }

    }

    @Test
    void registersConversationIdObservationHandlerWithChatClient() {
        contextRunner.run(context -> {
            assertThat(context).hasSingleBean(OpenInferenceChatClientObservationConvention.class);
            assertThat(context).hasSingleBean(OpenInferenceConversationIdObservationHandler.class);
        });
    }

    @Test
    void doesNotRegisterConversationIdObservationHandlerWhenChatClientNotOnClasspath() {
        contextRunner.withClassLoader(new FilteredClassLoader(ChatClientObservationConvention.class))
                .run(context -> {
                    assertThat(context).doesNotHaveBean(OpenInferenceChatClientObservationConvention.class);
                    assertThat(context).doesNotHaveBean(OpenInferenceConversationIdObservationHandler.class);
                });
    }

}
