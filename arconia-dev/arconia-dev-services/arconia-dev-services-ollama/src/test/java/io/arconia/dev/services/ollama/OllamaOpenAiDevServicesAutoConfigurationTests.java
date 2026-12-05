package io.arconia.dev.services.ollama;

import org.junit.jupiter.api.Test;
import org.springframework.ai.model.ollama.autoconfigure.OllamaConnectionDetails;
import org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration;
import org.springframework.ai.model.openai.autoconfigure.OpenAiConnectionDetails;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.beans.factory.NoUniqueBeanDefinitionException;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.arconia.dev.services.ollama.OllamaOpenAiDevServicesAutoConfiguration.OllamaOpenAiConnectionDetails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

/**
 * Unit tests for {@link OllamaOpenAiDevServicesAutoConfiguration}.
 */
class OllamaOpenAiDevServicesAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    OllamaDevServicesAutoConfiguration.class,
                    OllamaOpenAiDevServicesAutoConfiguration.class))
            .withPropertyValues("arconia.dev.services.ollama.ignore-native-service=true");

    /**
     * The context runner without the Ollama Dev Service, as when a native Ollama service is used.
     */
    private final ApplicationContextRunner contextRunnerWithoutContainer = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OllamaOpenAiDevServicesAutoConfiguration.class));

    @Test
    void connectionDetailsProvided() {
        contextRunner
                .run(context -> assertThat(context).hasSingleBean(OllamaOpenAiConnectionDetails.class));
    }

    @Test
    void connectionDetailsNotProvidedWhenDevServicesGloballyDisabled() {
        contextRunner
                .withPropertyValues("arconia.dev.services.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(OpenAiConnectionDetails.class));
    }

    @Test
    void connectionDetailsNotProvidedWhenOllamaDevServiceDisabled() {
        contextRunner
                .withPropertyValues("arconia.dev.services.ollama.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(OpenAiConnectionDetails.class));
    }

    @Test
    void connectionDetailsNotProvidedWhenOpenAiCompatibilityDisabled() {
        contextRunner
                .withPropertyValues("arconia.dev.services.ollama.openai-compatibility.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(OpenAiConnectionDetails.class));
    }

    @Test
    void connectionDetailsNotProvidedWhenOpenAiNotOnClasspath() {
        contextRunner
                .withClassLoader(new FilteredClassLoader(OpenAiConnectionDetails.class))
                .run(context -> assertThat(context).doesNotHaveBean(OllamaOpenAiConnectionDetails.class));
    }

    @Test
    void userOpenAiPropertiesLeftUntouched() {
        contextRunnerWithoutContainer
                .withPropertyValues(
                        "spring.ai.ollama.base-url=http://custom-host:8080",
                        "spring.ai.openai.base-url=https://api.openai.com",
                        "spring.ai.openai.api-key=user-api-key")
                .run(context -> {
                    // The connection details take precedence over the properties, which keep their values.
                    var connectionDetails = context.getBean(OpenAiConnectionDetails.class);
                    assertThat(connectionDetails.getBaseUrl()).isEqualTo("http://custom-host:8080/v1");
                    assertThat(connectionDetails.getApiKey()).isEqualTo("ollama");
                    assertThat(context.getEnvironment().getProperty("spring.ai.openai.base-url")).isEqualTo("https://api.openai.com");
                    assertThat(context.getEnvironment().getProperty("spring.ai.openai.api-key")).isEqualTo("user-api-key");
                });
    }

    @Test
    void userConnectionDetailsTakePrecedence() {
        contextRunner
                .withUserConfiguration(OwnOpenAiConnectionDetailsConfiguration.class)
                .run(context -> {
                    assertThat(context).hasSingleBean(OpenAiConnectionDetails.class);
                    assertThat(context.getBean(OpenAiConnectionDetails.class).getBaseUrl()).isEqualTo("https://api.openai.com");
                });
    }

    @Test
    void springAiConnectionDetailsBackOff() {
        contextRunnerWithoutContainer
                .withConfiguration(AutoConfigurations.of(OpenAiChatAutoConfiguration.class))
                .withBean(ToolCallingManager.class, () -> ToolCallingManager.builder().build())
                .withPropertyValues(
                        "spring.ai.openai.base-url=https://api.openai.com",
                        "spring.ai.openai.api-key=user-api-key")
                .run(context -> {
                    assertThat(context).hasSingleBean(OpenAiConnectionDetails.class);
                    assertThat(context).hasSingleBean(OllamaOpenAiConnectionDetails.class);
                    assertThat(context).hasSingleBean(OpenAiChatModel.class);
                });
    }

    @Test
    void resolvesFromConnectionDetailsWhenNoContainer() {
        contextRunnerWithoutContainer
                .withBean(OllamaConnectionDetails.class, () -> () -> "http://shared-host:12345")
                .run(context -> assertThat(context.getBean(OpenAiConnectionDetails.class).getBaseUrl())
                        .isEqualTo("http://shared-host:12345/v1"));
    }

    @Test
    void failsWhenSeveralOllamaConnectionDetailsAreAvailable() {
        contextRunnerWithoutContainer
                .withBean("first", OllamaConnectionDetails.class, () -> () -> "http://first-host:11434")
                .withBean("second", OllamaConnectionDetails.class, () -> () -> "http://second-host:11434")
                .run(context -> assertThatExceptionOfType(NoUniqueBeanDefinitionException.class)
                        .isThrownBy(() -> context.getBean(OpenAiConnectionDetails.class).getBaseUrl()));
    }

    @Test
    void fallsBackToDefaultOllamaUrlWhenNoContainer() {
        contextRunnerWithoutContainer
                .run(context -> {
                    var connectionDetails = context.getBean(OpenAiConnectionDetails.class);
                    assertThat(connectionDetails.getBaseUrl()).isEqualTo("http://localhost:11434/v1");
                    assertThat(connectionDetails.getApiKey()).isEqualTo("ollama");
                });
    }

    @Test
    void fallsBackToCustomOllamaUrlWhenNoContainer() {
        contextRunnerWithoutContainer
                .withPropertyValues("spring.ai.ollama.base-url=http://custom-host:8080/")
                .run(context -> assertThat(context.getBean(OpenAiConnectionDetails.class).getBaseUrl())
                        .isEqualTo("http://custom-host:8080/v1"));
    }

    @Configuration(proxyBeanMethods = false)
    static class OwnOpenAiConnectionDetailsConfiguration {

        @Bean
        OpenAiConnectionDetails ownOpenAiConnectionDetails() {
            return new OpenAiConnectionDetails() {

                @Override
                public String getBaseUrl() {
                    return "https://api.openai.com";
                }

                @Override
                public String getApiKey() {
                    return "user-api-key";
                }

            };
        }

    }

}
