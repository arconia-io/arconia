package io.arconia.dev.services.floci.aws;

import io.awspring.cloud.autoconfigure.core.AwsAutoConfiguration;
import io.awspring.cloud.autoconfigure.core.CredentialsProviderAutoConfiguration;
import io.awspring.cloud.autoconfigure.core.RegionProviderAutoConfiguration;
import io.awspring.cloud.autoconfigure.sqs.SqsAutoConfiguration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;

import software.amazon.awssdk.services.sqs.SqsAsyncClient;

import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for the Floci AWS Dev Service with Spring Cloud AWS SQS.
 */
@DisabledIfDockerUnavailable
class FlociAwsSqsDevServiceIT {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    FlociAwsDevServicesAutoConfiguration.class,
                    ServiceConnectionAutoConfiguration.class,
                    CredentialsProviderAutoConfiguration.class,
                    RegionProviderAutoConfiguration.class,
                    AwsAutoConfiguration.class,
                    SqsAutoConfiguration.class
            ));

    @Test
    void shouldSendAndReceiveMessage() {
        contextRunner.run(context -> {
            var sqsClient = context.getBean(SqsAsyncClient.class);

            String queueUrl = sqsClient.createQueue(b -> b.queueName("dust-readings")).get().queueUrl();
            sqsClient.sendMessage(b -> b.queueUrl(queueUrl).messageBody("""
                    {"event":"dust.surge","location":"svalbard","observer":"lord_asriel"}
                    """));

            var messages = sqsClient.receiveMessage(b -> b.queueUrl(queueUrl).maxNumberOfMessages(1)).get().messages();
            assertThat(messages).hasSize(1);
            assertThat(messages.getFirst().body()).contains("lord_asriel");
        });
    }

}
