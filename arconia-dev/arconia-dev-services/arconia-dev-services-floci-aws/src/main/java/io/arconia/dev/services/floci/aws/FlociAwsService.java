package io.arconia.dev.services.floci.aws;

import java.util.function.Consumer;

import io.floci.testcontainers.FlociContainer;

/**
 * AWS services that can be selected for the Floci AWS Dev Service.
 * <p>
 * The list covers the services applications use the most. A container customizer can enable
 * any other service Floci supports.
 */
public enum FlociAwsService {

    /**
     * Amazon API Gateway, for REST, HTTP, and WebSocket APIs.
     */
    API_GATEWAY(container -> container
            .withApiGatewayConfig(config -> config.enabled(true))
            .withApiGatewayV2Config(config -> config.enabled(true))),

    /**
     * AWS AppConfig, for both managing and retrieving configuration.
     */
    APP_CONFIG(container -> container
            .withAppConfigConfig(config -> config.enabled(true))
            .withAppConfigDataConfig(config -> config.enabled(true))),

    /**
     * Amazon Bedrock, for both managing and calling models.
     */
    BEDROCK(container -> container
            .withBedrockConfig(config -> config.enabled(true))
            .withBedrockRuntimeConfig(config -> config.enabled(true))),

    /**
     * AWS CloudFormation.
     */
    CLOUDFORMATION(container -> container.withCloudFormationConfig(config -> config.enabled(true))),

    /**
     * Amazon CloudWatch Logs.
     */
    CLOUDWATCH_LOGS(container -> container.withCloudWatchLogsConfig(config -> config.enabled(true))),

    /**
     * Amazon CloudWatch metrics.
     */
    CLOUDWATCH_METRICS(container -> container.withCloudWatchMetricsConfig(config -> config.enabled(true))),

    /**
     * Amazon Cognito user pools.
     */
    COGNITO(container -> container.withCognitoConfig(config -> config.enabled(true))),

    /**
     * Amazon DynamoDB, including DynamoDB Streams.
     */
    DYNAMODB(container -> container.withDynamoDbConfig(config -> config.enabled(true))),

    /**
     * Amazon ElastiCache.
     */
    ELASTICACHE(container -> container.withElastiCacheConfig(config -> config.enabled(true))),

    /**
     * Amazon EventBridge.
     */
    EVENTBRIDGE(container -> container.withEventBridgeConfig(config -> config.enabled(true))),

    /**
     * Amazon EventBridge Scheduler.
     */
    EVENTBRIDGE_SCHEDULER(container -> container.withSchedulerConfig(config -> config.enabled(true))),

    /**
     * AWS Identity and Access Management (IAM), including the Security Token Service (STS).
     */
    IAM(container -> container.withIamConfig(config -> config.enabled(true))),

    /**
     * Amazon Kinesis Data Streams.
     */
    KINESIS(container -> container.withKinesisConfig(config -> config.enabled(true))),

    /**
     * AWS Key Management Service (KMS).
     */
    KMS(container -> container.withKmsConfig(config -> config.enabled(true))),

    /**
     * AWS Lambda.
     */
    LAMBDA(container -> container.withLambdaConfig(config -> config.enabled(true))),

    /**
     * Amazon Managed Streaming for Apache Kafka (MSK).
     */
    MSK(container -> container.withMskConfig(config -> config.enabled(true))),

    /**
     * Amazon OpenSearch Service.
     */
    OPENSEARCH(container -> container.withOpenSearchConfig(config -> config.enabled(true))),

    /**
     * Amazon Relational Database Service (RDS).
     */
    RDS(container -> container.withRdsConfig(config -> config.enabled(true))),

    /**
     * Amazon Simple Storage Service (S3).
     */
    S3(container -> container.withS3Config(config -> config.enabled(true))),

    /**
     * Amazon S3 Vectors.
     */
    S3_VECTORS(container -> container.withS3VectorsConfig(config -> config.enabled(true))),

    /**
     * AWS Secrets Manager.
     */
    SECRETS_MANAGER(container -> container.withSecretsManagerConfig(config -> config.enabled(true))),

    /**
     * Amazon Simple Email Service (SES).
     */
    SES(container -> container.withSesConfig(config -> config.enabled(true))),

    /**
     * Amazon Simple Notification Service (SNS).
     */
    SNS(container -> container.withSnsConfig(config -> config.enabled(true))),

    /**
     * Amazon Simple Queue Service (SQS).
     */
    SQS(container -> container.withSqsConfig(config -> config.enabled(true))),

    /**
     * AWS Systems Manager (SSM), including Parameter Store.
     */
    SSM(container -> container.withSsmConfig(config -> config.enabled(true))),

    /**
     * AWS Step Functions.
     */
    STEP_FUNCTIONS(container -> container.withStepFunctionsConfig(config -> config.enabled(true)));

    private final Consumer<FlociContainer> enabler;

    FlociAwsService(Consumer<FlociContainer> enabler) {
        this.enabler = enabler;
    }

    /**
     * Enable this service in the given container.
     */
    void enable(FlociContainer container) {
        enabler.accept(container);
    }

}
