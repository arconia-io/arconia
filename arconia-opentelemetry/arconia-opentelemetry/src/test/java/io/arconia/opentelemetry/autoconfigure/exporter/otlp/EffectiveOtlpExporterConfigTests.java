package io.arconia.opentelemetry.autoconfigure.exporter.otlp;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import io.opentelemetry.sdk.common.export.MemoryMode;
import io.opentelemetry.sdk.common.export.RetryPolicy;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.ssl.DefaultSslBundleRegistry;
import org.springframework.boot.ssl.SslBundle;
import org.springframework.boot.ssl.SslBundleKey;
import org.springframework.boot.ssl.SslOptions;
import org.springframework.boot.ssl.pem.PemSslStoreBundle;
import org.springframework.boot.ssl.pem.PemSslStoreDetails;

import io.arconia.opentelemetry.autoconfigure.exporter.OpenTelemetryExporterProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * Unit tests for {@link EffectiveOtlpExporterConfig}.
 */
class EffectiveOtlpExporterConfigTests {

    private static final String SIGNAL_PATH = "/v1/traces";

    private final OpenTelemetryExporterProperties commonProperties = new OpenTelemetryExporterProperties();

    private final OtlpExporterConfig signalProperties = new OtlpExporterConfig();

    private final EffectiveOtlpExporterConfig config = new EffectiveOtlpExporterConfig(commonProperties, signalProperties);

    @Test
    void whenCommonPropertiesNullThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new EffectiveOtlpExporterConfig(null, signalProperties))
                .withMessage("commonProperties cannot be null");
    }

    @Test
    void whenSignalPropertiesNullThenThrow() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new EffectiveOtlpExporterConfig(commonProperties, null))
                .withMessage("signalProperties cannot be null");
    }

    @Nested
    class ProtocolResolution {

        @Test
        void defaultsToHttpProtobuf() {
            assertThat(config.getProtocol()).isEqualTo(Protocol.HTTP_PROTOBUF);
        }

        @Test
        void usesCommonProtocol() {
            commonProperties.getOtlp().setProtocol(Protocol.GRPC);

            assertThat(config.getProtocol()).isEqualTo(Protocol.GRPC);
        }

        @Test
        void signalProtocolTakesPrecedence() {
            commonProperties.getOtlp().setProtocol(Protocol.GRPC);
            signalProperties.setProtocol(Protocol.HTTP_PROTOBUF);

            assertThat(config.getProtocol()).isEqualTo(Protocol.HTTP_PROTOBUF);
        }

    }

    @Nested
    class UrlResolution {

        @Test
        void defaultsToLocalhost() {
            assertThat(config.getUrl(Protocol.HTTP_PROTOBUF, SIGNAL_PATH)).isEqualTo("http://localhost:4318/v1/traces");
            assertThat(config.getUrl(Protocol.GRPC, SIGNAL_PATH)).isEqualTo("http://localhost:4317");
        }

        @Test
        void appendsSignalPathToCommonEndpointForHttpProtobuf() {
            commonProperties.getOtlp().setEndpoint(URI.create("https://example.com/otel"));

            assertThat(config.getUrl(Protocol.HTTP_PROTOBUF, SIGNAL_PATH)).isEqualTo("https://example.com/otel/v1/traces");
        }

        @Test
        void appendsSignalPathToCommonEndpointWithTrailingSlash() {
            commonProperties.getOtlp().setEndpoint(URI.create("https://example.com/otel/"));

            assertThat(config.getUrl(Protocol.HTTP_PROTOBUF, SIGNAL_PATH)).isEqualTo("https://example.com/otel/v1/traces");
        }

        @Test
        void usesCommonEndpointAsItIsForGrpc() {
            commonProperties.getOtlp().setEndpoint(URI.create("https://example.com/otel"));

            assertThat(config.getUrl(Protocol.GRPC, SIGNAL_PATH)).isEqualTo("https://example.com/otel");
        }

        @Test
        void usesSignalEndpointAsItIs() {
            commonProperties.getOtlp().setEndpoint(URI.create("https://example.com/otel"));
            signalProperties.setEndpoint(URI.create("https://traces.example.com/custom"));

            assertThat(config.getUrl(Protocol.HTTP_PROTOBUF, SIGNAL_PATH)).isEqualTo("https://traces.example.com/custom");
            assertThat(config.getUrl(Protocol.GRPC, SIGNAL_PATH)).isEqualTo("https://traces.example.com/custom");
        }

        @ParameterizedTest
        @ValueSource(strings = { "otel-collector:4318", "localhost:4318", "http:localhost:4318", "grpc://localhost:4317" })
        void failsWhenCommonEndpointIsNotAnHttpUrl(String endpoint) {
            commonProperties.getOtlp().setEndpoint(URI.create(endpoint));

            assertThatIllegalStateException().isThrownBy(() -> config.getUrl(Protocol.HTTP_PROTOBUF, SIGNAL_PATH))
                    .withMessage("The OTLP endpoint '%s' must start with http:// or https://".formatted(endpoint));
            assertThatIllegalStateException().isThrownBy(() -> config.getUrl(Protocol.GRPC, SIGNAL_PATH))
                    .withMessage("The OTLP endpoint '%s' must start with http:// or https://".formatted(endpoint));
        }

        @Test
        void failsWhenSignalEndpointIsNotAnHttpUrl() {
            signalProperties.setEndpoint(URI.create("otel-collector:4318"));

            assertThatIllegalStateException().isThrownBy(() -> config.getUrl(Protocol.HTTP_PROTOBUF, SIGNAL_PATH))
                    .withMessage("The OTLP endpoint 'otel-collector:4318' must start with http:// or https://");
        }

        @ParameterizedTest
        @ValueSource(strings = { "http://collector:4318?tenant=acme", "http://collector:4318/otlp#fragment" })
        void failsWhenCommonEndpointHasQueryOrFragmentForHttpProtobuf(String endpoint) {
            commonProperties.getOtlp().setEndpoint(URI.create(endpoint));

            assertThatIllegalStateException()
                    .isThrownBy(() -> config.getUrl(Protocol.HTTP_PROTOBUF, SIGNAL_PATH))
                    .withMessageContaining("can't have a query or a fragment")
                    .withMessageNotContaining("acme");
        }

        @Test
        void signalEndpointWithQueryIsUsedAsItIs() {
            signalProperties.setEndpoint(URI.create("http://collector:4318/v1/traces?tenant=acme"));

            assertThat(config.getUrl(Protocol.HTTP_PROTOBUF, SIGNAL_PATH)).isEqualTo("http://collector:4318/v1/traces?tenant=acme");
        }

        @Test
        void failureDoesNotIncludeUserInformation() {
            commonProperties.getOtlp().setEndpoint(URI.create("user:secret@otel-collector:4318"));

            assertThatIllegalStateException().isThrownBy(() -> config.getUrl(Protocol.HTTP_PROTOBUF, SIGNAL_PATH))
                    .withMessage("The OTLP endpoint 'otel-collector:4318' must start with http:// or https://");
        }

    }

    @Nested
    class TimeoutResolution {

        @Test
        void usesCommonTimeouts() {
            assertThat(config.getTimeout()).isEqualTo(Duration.ofSeconds(10));
            assertThat(config.getConnectTimeout()).isEqualTo(Duration.ofSeconds(10));
        }

        @Test
        void signalTimeoutsTakePrecedence() {
            signalProperties.setTimeout(Duration.ofSeconds(3));
            signalProperties.setConnectTimeout(Duration.ofSeconds(2));

            assertThat(config.getTimeout()).isEqualTo(Duration.ofSeconds(3));
            assertThat(config.getConnectTimeout()).isEqualTo(Duration.ofSeconds(2));
        }

    }

    @Nested
    class CompressionResolution {

        @Test
        void usesCommonCompression() {
            assertThat(config.getCompression()).isEqualTo("gzip");
        }

        @Test
        void signalCompressionTakesPrecedence() {
            signalProperties.setCompression(Compression.NONE);

            assertThat(config.getCompression()).isEqualTo("none");
        }

    }

    @Nested
    class RetryResolution {

        @Test
        void usesCommonRetry() {
            RetryConfig commonRetry = commonProperties.getOtlp().getRetry();
            commonRetry.setMaxAttempts(3);
            commonRetry.getBackoff().setFirstBackoff(Duration.ofSeconds(2));
            commonRetry.getBackoff().setMaxBackoff(Duration.ofSeconds(20));
            commonRetry.getBackoff().setMultiplier(2.0);

            RetryPolicy retryPolicy = config.getRetryPolicy();

            assertThat(retryPolicy.getMaxAttempts()).isEqualTo(3);
            assertThat(retryPolicy.getInitialBackoff()).isEqualTo(Duration.ofSeconds(2));
            assertThat(retryPolicy.getMaxBackoff()).isEqualTo(Duration.ofSeconds(20));
            assertThat(retryPolicy.getBackoffMultiplier()).isEqualTo(2.0);
        }

        @Test
        void signalRetryTakesPrecedence() {
            commonProperties.getOtlp().getRetry().setMaxAttempts(3);
            SignalRetryConfig retry = signalProperties.getRetry();
            retry.setMaxAttempts(2);
            retry.getBackoff().setFirstBackoff(Duration.ofMillis(500));
            retry.getBackoff().setMaxBackoff(Duration.ofSeconds(10));
            retry.getBackoff().setMultiplier(3.0);

            RetryPolicy retryPolicy = config.getRetryPolicy();

            assertThat(retryPolicy.getMaxAttempts()).isEqualTo(2);
            assertThat(retryPolicy.getInitialBackoff()).isEqualTo(Duration.ofMillis(500));
            assertThat(retryPolicy.getMaxBackoff()).isEqualTo(Duration.ofSeconds(10));
            assertThat(retryPolicy.getBackoffMultiplier()).isEqualTo(3.0);
        }

        @Test
        void singleAttemptMeansNoRetries() {
            signalProperties.getRetry().setMaxAttempts(1);

            assertThat(config.getRetryPolicy()).isNull();
        }

        @ParameterizedTest
        @ValueSource(ints = { 0, 6 })
        void failsWhenMaxAttemptsIsOutOfRange(int maxAttempts) {
            commonProperties.getOtlp().getRetry().setMaxAttempts(maxAttempts);

            assertThatIllegalStateException()
                    .isThrownBy(config::getRetryPolicy)
                    .withMessage("The 'retry.max-attempts' property of the OTLP exporter must be between 1 and 5, but it's %s".formatted(maxAttempts));
        }

        @Test
        void failsWhenBackoffIsNotPositive() {
            signalProperties.getRetry().getBackoff().setFirstBackoff(Duration.ZERO);

            assertThatIllegalStateException()
                    .isThrownBy(config::getRetryPolicy)
                    .withMessageContaining("'retry.backoff.first-backoff'");
        }

        @Test
        void failsWhenMultiplierIsNotPositive() {
            commonProperties.getOtlp().getRetry().getBackoff().setMultiplier(0);

            assertThatIllegalStateException()
                    .isThrownBy(config::getRetryPolicy)
                    .withMessageContaining("'retry.backoff.multiplier'");
        }

        @Test
        void unsetSignalRetrySettingsFallBackToCommon() {
            commonProperties.getOtlp().getRetry().getBackoff().setMaxBackoff(Duration.ofSeconds(30));
            signalProperties.getRetry().setMaxAttempts(3);

            RetryPolicy retryPolicy = config.getRetryPolicy();

            assertThat(retryPolicy.getMaxAttempts()).isEqualTo(3);
            assertThat(retryPolicy.getMaxBackoff()).isEqualTo(Duration.ofSeconds(30));
            assertThat(retryPolicy.getInitialBackoff()).isEqualTo(Duration.ofSeconds(1));
            assertThat(retryPolicy.getBackoffMultiplier()).isEqualTo(1.5);
        }

    }

    @Nested
    class HeaderResolution {

        @Test
        void laterSourcesOverrideEarlierOnes() {
            OtlpConnectionDetails connectionDetails = new OtlpConnectionDetails() {
                @Override
                public Map<String, String> getHeaders() {
                    return Map.of("Authorization", "from-connection-details", "X-Details", "details");
                }
            };
            commonProperties.getOtlp().setHeaders(Map.of("Authorization", "from-common", "X-Common", "common"));
            signalProperties.setHeaders(Map.of("X-Common", "from-signal"));

            assertThat(config.getHeaders(connectionDetails)).containsExactlyInAnyOrderEntriesOf(Map.of(
                    "Authorization", "from-common",
                    "X-Details", "details",
                    "X-Common", "from-signal"));
        }

    }

    @Nested
    class MetricsResolution {

        @Test
        void usesCommonMetrics() {
            commonProperties.getOtlp().setMetrics(true);

            assertThat(config.isMetrics()).isTrue();
        }

        @Test
        void signalMetricsTakesPrecedence() {
            commonProperties.getOtlp().setMetrics(true);
            signalProperties.setMetrics(false);

            assertThat(config.isMetrics()).isFalse();
        }

    }

    @Nested
    class SslBundleResolution {

        private final SslBundle sslBundle = SslBundle.of(new PemSslStoreBundle(null, PemSslStoreDetails.forCertificate("classpath:ssl/ca.crt")));

        @Test
        void noSslBundleByDefault() {
            assertThat(config.getSslBundleName()).isNull();
            assertThat(config.getSslBundle(null)).isNull();
        }

        @Test
        void usesCommonSslBundle() {
            commonProperties.getOtlp().getSsl().setBundle("otlp");

            assertThat(config.getSslBundle(new DefaultSslBundleRegistry("otlp", sslBundle))).isSameAs(sslBundle);
        }

        @Test
        void signalSslBundleTakesPrecedence() {
            commonProperties.getOtlp().getSsl().setBundle("common");
            signalProperties.getSsl().setBundle("signal");

            assertThat(config.getSslBundleName()).isEqualTo("signal");
        }

        @Test
        void whenSslBundleConfiguredWithoutSslBundlesThenThrow() {
            commonProperties.getOtlp().getSsl().setBundle("otlp");

            assertThatIllegalStateException()
                    .isThrownBy(() -> config.getSslBundle(null))
                    .withMessage("The SSL bundle 'otlp' is configured for the OTLP exporter, but no SSL bundles are available");
        }

        @Test
        void failsWhenSslBundleRestrictsCiphers() {
            SslBundle restricted = SslBundle.of(sslBundle.getStores(), SslBundleKey.NONE,
                    SslOptions.of(new String[] { "TLS_AES_256_GCM_SHA384" }, null));

            assertThatIllegalStateException()
                    .isThrownBy(() -> EffectiveOtlpExporterConfig.getEnabledProtocols(restricted))
                    .withMessageContaining("restricts the ciphers");
        }

        @Test
        void trustManagerFromSslBundle() {
            assertThat(EffectiveOtlpExporterConfig.getTrustManager(sslBundle)).isNotNull();
        }

    }

    @Nested
    class ProxyResolution {

        @Test
        void noProxyByDefault() {
            assertThat(config.hasProxy()).isFalse();
            assertThat(config.getProxyOptions()).isNull();
        }

        @Test
        void usesCommonProxy() {
            commonProperties.getOtlp().getProxy().setHost("proxy.example.com");
            commonProperties.getOtlp().getProxy().setPort(3128);

            assertThat(config.hasProxy()).isTrue();
            assertThat(selectedProxy(config)).isEqualTo(InetSocketAddress.createUnresolved("proxy.example.com", 3128));
        }

        @Test
        void signalProxyTakesPrecedence() {
            commonProperties.getOtlp().getProxy().setHost("proxy.example.com");
            commonProperties.getOtlp().getProxy().setPort(3128);
            signalProperties.getProxy().setHost("traces-proxy.example.com");
            signalProperties.getProxy().setPort(8080);

            assertThat(selectedProxy(config)).isEqualTo(InetSocketAddress.createUnresolved("traces-proxy.example.com", 8080));
        }

        @Test
        void whenProxyPortMissingThenThrow() {
            commonProperties.getOtlp().getProxy().setHost("proxy.example.com");

            assertThatIllegalStateException()
                    .isThrownBy(config::getProxyOptions)
                    .withMessageStartingWith("The OTLP exporter proxy 'proxy.example.com' requires a port between 1 and 65535, but it's null");
        }

        private static SocketAddress selectedProxy(EffectiveOtlpExporterConfig config) {
            List<Proxy> proxies = config.getProxyOptions().getProxySelector().select(URI.create("https://otlp.example.com:4318"));
            assertThat(proxies).hasSize(1);
            assertThat(proxies.get(0).type()).isEqualTo(Proxy.Type.HTTP);
            return proxies.get(0).address();
        }

    }

    @Nested
    class LoggableUrl {

        @Test
        void keepsSchemeHostPortAndPath() {
            assertThat(EffectiveOtlpExporterConfig.toLoggableUrl("https://otlp.example.com:4318/v1/traces"))
                    .isEqualTo("https://otlp.example.com:4318/v1/traces");
        }

        @Test
        void removesUserInfoQueryAndFragment() {
            assertThat(EffectiveOtlpExporterConfig.toLoggableUrl("https://user:secret@otlp.example.com/v1/traces?api-key=secret#part"))
                    .isEqualTo("https://otlp.example.com/v1/traces");
        }

        @Test
        void hidesUnparseableUrl() {
            assertThat(EffectiveOtlpExporterConfig.toLoggableUrl("not a url")).isEqualTo("<unparseable URL>");
            assertThat(EffectiveOtlpExporterConfig.toLoggableUrl("otlp.example.com:4317")).isEqualTo("<unparseable URL>");
        }

    }

    @Test
    void usesCommonMemoryMode() {
        commonProperties.setMemoryMode(MemoryMode.IMMUTABLE_DATA);

        assertThat(config.getMemoryMode()).isEqualTo(MemoryMode.IMMUTABLE_DATA);
    }

}
