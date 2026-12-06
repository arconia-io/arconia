package io.arconia.dev.services.floci.aws;

import io.awspring.cloud.autoconfigure.core.AwsAutoConfiguration;
import io.awspring.cloud.autoconfigure.core.CredentialsProviderAutoConfiguration;
import io.awspring.cloud.autoconfigure.core.RegionProviderAutoConfiguration;
import io.awspring.cloud.autoconfigure.s3.S3AutoConfiguration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.testcontainers.service.connection.ServiceConnectionAutoConfiguration;

import software.amazon.awssdk.services.s3.S3Client;

import io.arconia.dev.services.tests.DisabledIfDockerUnavailable;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for the Floci AWS Dev Service with Spring Cloud AWS S3.
 */
@DisabledIfDockerUnavailable
class FlociAwsS3DevServiceIT {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    FlociAwsDevServicesAutoConfiguration.class,
                    ServiceConnectionAutoConfiguration.class,
                    CredentialsProviderAutoConfiguration.class,
                    RegionProviderAutoConfiguration.class,
                    AwsAutoConfiguration.class,
                    S3AutoConfiguration.class
            ));

    @Test
    void shouldCreateBucket() {
        contextRunner.run(context -> {
            var s3Client = context.getBean(S3Client.class);
            s3Client.createBucket(b -> b.bucket("pandora-bucket"));
            var buckets = s3Client.listBuckets().buckets();
            assertThat(buckets).anyMatch(b -> b.name().equals("pandora-bucket"));
        });
    }

    @Test
    void shouldCreateClientWhenPathStyleAccessIsConfigured() {
        contextRunner
                .withPropertyValues("spring.cloud.aws.s3.path-style-access-enabled=true")
                .run(context -> assertThat(context.getBean(S3Client.class).listBuckets().buckets()).isNotNull());
    }

    @Test
    void shouldRunInitScriptsBeforeStartup() {
        contextRunner
                .withPropertyValues("arconia.dev.services.floci-aws.init-script-paths=classpath:floci/create-bucket.sh")
                .run(context -> {
                    var buckets = context.getBean(S3Client.class).listBuckets().buckets();
                    assertThat(buckets).anyMatch(b -> b.name().equals("init-script-bucket"));
                });
    }

    @Test
    void shouldFailStartupWhenInitScriptFails() {
        contextRunner
                .withPropertyValues(
                        "arconia.dev.services.floci-aws.init-script-paths=classpath:floci/fail.sh",
                        "arconia.dev.services.floci-aws.startup-timeout=10s")
                // Floci stops when a script fails, but the wait strategy only notices it when the startup timeout is over.
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().hasStackTraceContaining("Container exited"));
    }

}
