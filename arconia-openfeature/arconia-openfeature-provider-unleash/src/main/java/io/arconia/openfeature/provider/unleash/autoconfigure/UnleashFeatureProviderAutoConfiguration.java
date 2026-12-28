package io.arconia.openfeature.provider.unleash.autoconfigure;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Clock;
import java.util.UUID;

import dev.openfeature.sdk.FeatureProvider;

import io.getunleash.engine.UnleashEngine;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.HttpClientSettings;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.provider.unleash.UnleashFeatureProvider;

/**
 * Auto-configuration for the OpenFeature provider for Unleash.
 */
@AutoConfiguration(before = OpenFeatureAutoConfiguration.class, after = RestClientAutoConfiguration.class)
@ConditionalOnClass({ FeatureProvider.class, UnleashEngine.class, RestClient.class })
@ConditionalOnBooleanProperty(prefix = UnleashProperties.CONFIG_PREFIX, name = "enabled", matchIfMissing = true)
@EnableConfigurationProperties(UnleashProperties.class)
public final class UnleashFeatureProviderAutoConfiguration {

    private static final String APPLICATION_NAME_PROPERTY = "spring.application.name";

    private static final String DEFAULT_APPLICATION_NAME = "application";

    @Bean
    @ConditionalOnMissingBean(UnleashConnectionDetails.class)
    PropertiesUnleashConnectionDetails unleashConnectionDetails(UnleashProperties properties) {
        return new PropertiesUnleashConnectionDetails(properties);
    }

    /**
     * The provider calls Unleash with the HTTP client settings of the application, such as
     * its SSL bundle, and with timeouts of its own, so that an Unleash that doesn't answer
     * can't hold up the startup of the application for long.
     * <p>
     * The OpenFeature API shuts the provider down, so Spring doesn't do it a second time.
     */
    @Bean(destroyMethod = "")
    @ConditionalOnMissingBean
    UnleashFeatureProvider unleashFeatureProvider(UnleashProperties properties, UnleashConnectionDetails connectionDetails, Environment environment,
            ObjectProvider<RestClient.Builder> restClientBuilder, ObjectProvider<ClientHttpRequestFactoryBuilder<?>> requestFactoryBuilder,
            ObjectProvider<HttpClientSettings> httpClientSettings, ObjectProvider<Clock> clock) {
        HttpClientSettings settings = httpClientSettings.getIfAvailable(HttpClientSettings::defaults)
                .withTimeouts(properties.getConnectTimeout(), properties.getReadTimeout());
        RestClient.Builder builder = restClientBuilder.getIfAvailable(RestClient::builder).clone()
                .requestFactory(requestFactoryBuilder.getIfAvailable(ClientHttpRequestFactoryBuilder::detect).build(settings))
                .baseUrl(connectionDetails.getUrl());
        properties.getHeaders().forEach(builder::defaultHeader);
        String apiToken = connectionDetails.getApiToken();
        if (StringUtils.hasText(apiToken)) {
            // Unleash expects the token as it is, with no scheme in front of it.
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, apiToken);
        }

        return UnleashFeatureProvider.builder()
                .restClientBuilder(builder)
                .appName(StringUtils.hasText(properties.getAppName()) ? properties.getAppName()
                        : environment.getProperty(APPLICATION_NAME_PROPERTY, DEFAULT_APPLICATION_NAME))
                .instanceId(StringUtils.hasText(properties.getInstanceId()) ? properties.getInstanceId() : hostName())
                .environment(properties.getEnvironment())
                .projectName(properties.getProjectName())
                .namePrefix(properties.getNamePrefix())
                .fetchInterval(properties.getFetchInterval())
                .gracePeriod(properties.getGracePeriod())
                .backupFile(properties.getBackupFile())
                .maxResponseSize(properties.getMaxResponseSize())
                .metricsEnabled(properties.getMetrics().isEnabled())
                .metricsInterval(properties.getMetrics().getInterval())
                .observationsEnabled(properties.getObservations().isEnabled())
                .clock(clock.getIfUnique(Clock::systemUTC))
                .build();
    }

    /**
     * The name of the host, or a generated identifier when the host has no name.
     */
    private static String hostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException ex) {
            return "generated-" + UUID.randomUUID();
        }
    }

    /**
     * Implementation of {@link UnleashConnectionDetails} that uses properties to determine the Unleash endpoint.
     */
    static final class PropertiesUnleashConnectionDetails implements UnleashConnectionDetails {

        private final UnleashProperties properties;

        PropertiesUnleashConnectionDetails(UnleashProperties properties) {
            this.properties = properties;
        }

        @Override
        public URI getUrl() {
            return properties.getUrl();
        }

        @Override
        @Nullable
        public String getApiToken() {
            return properties.getApiToken();
        }

    }

}
