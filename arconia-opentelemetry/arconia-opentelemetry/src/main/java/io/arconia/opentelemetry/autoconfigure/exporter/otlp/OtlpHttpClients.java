package io.arconia.opentelemetry.autoconfigure.exporter.otlp;

import java.io.IOException;
import java.io.InputStream;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Internal;

/**
 * Creates the JDK {@link HttpClient} used to send telemetry to an OTLP endpoint over HTTP, and limits the
 * time spent reading its responses.
 * <p>
 * The client uses HTTP/1.1, which every OTLP endpoint supports. By default, the JDK client asks plaintext
 * servers to upgrade to HTTP/2 (h2c), which many servers and proxies reject by closing the connection, and it
 * negotiates HTTP/2 over TLS, which load balancers may forward to the backend as h2c. Since each export is a
 * single request, HTTP/2 brings little to OTLP.
 * <p>
 * Experimental and undocumented: setting the {@value #HTTP2_PROPERTY} system property or the
 * {@value #HTTP2_ENVIRONMENT_VARIABLE} environment variable to {@code true} lets the client negotiate HTTP/2
 * with endpoints using TLS. Plaintext endpoints always use HTTP/1.1.
 *
 * @see <a href="https://github.com/open-telemetry/opentelemetry-java/issues/8982">opentelemetry-java#8982</a>
 */
@Internal
public final class OtlpHttpClients {

    static final String HTTP2_PROPERTY = "arconia.otel.exporter.otlp.http2";

    static final String HTTP2_ENVIRONMENT_VARIABLE = "ARCONIA_OTEL_EXPORTER_OTLP_HTTP2";

    private static final Logger logger = LoggerFactory.getLogger(OtlpHttpClients.class);

    private OtlpHttpClients() {
    }

    public static HttpClient create(URI endpoint, Duration connectTimeout, @Nullable SSLContext sslContext,
            @Nullable SSLParameters sslParameters, @Nullable ProxySelector proxySelector) {
        Assert.notNull(endpoint, "endpoint cannot be null");
        Assert.notNull(connectTimeout, "connectTimeout cannot be null");
        // The JDK client rejects every request to such an endpoint, so it's reported when the application starts.
        Assert.isTrue(endpoint.getHost() != null, () -> ("The OTLP endpoint address '%s' has no host name the JDK HTTP client "
                + "accepts, such as one with an underscore. Use another name, such as a network alias, or another sender, "
                + "such as the OkHttp one.").formatted(address(endpoint)));
        HttpClient.Builder builder = HttpClient.newBuilder()
                .version(version(endpoint, isHttp2Enabled()))
                .connectTimeout(connectTimeout);
        if (sslContext != null) {
            builder.sslContext(sslContext);
        }
        if (sslParameters != null) {
            builder.sslParameters(sslParameters);
        }
        if (proxySelector != null) {
            builder.proxy(proxySelector);
        }
        return builder.build();
    }

    /**
     * Closes the response body when the timeout expires, which makes a read still in progress fail with an
     * {@link IOException}. The timeout of a JDK client request only covers the wait for the response headers,
     * so without this a server that stops sending the body would block the reading thread forever.
     * @return the pending timeout, to cancel once the body has been read
     */
    public static CompletableFuture<?> closeOnTimeout(InputStream body, Duration timeout) {
        Assert.notNull(body, "body cannot be null");
        Assert.notNull(timeout, "timeout cannot be null");
        CompletableFuture<Void> pendingTimeout = new CompletableFuture<>();
        pendingTimeout.thenRun(() -> {
            try {
                body.close();
            } catch (IOException ex) {
                logger.debug("Failed to close the body of the OTLP response", ex);
            }
        });
        return pendingTimeout.completeOnTimeout(null, timeout.toNanos(), TimeUnit.NANOSECONDS);
    }

    /**
     * The host and port of the endpoint, without any user information.
     */
    private static String address(URI endpoint) {
        String authority = endpoint.getRawAuthority();
        return authority != null ? authority.substring(authority.lastIndexOf('@') + 1) : "";
    }

    static HttpClient.Version version(URI endpoint, boolean http2Enabled) {
        if (http2Enabled && "https".equalsIgnoreCase(endpoint.getScheme())) {
            logger.info("Negotiating HTTP/2 with the OTLP endpoint {} (experimental)", EffectiveOtlpExporterConfig.toLoggableUrl(endpoint.toString()));
            return HttpClient.Version.HTTP_2;
        }
        return HttpClient.Version.HTTP_1_1;
    }

    private static boolean isHttp2Enabled() {
        String value = System.getProperty(HTTP2_PROPERTY);
        return Boolean.parseBoolean(value != null ? value : System.getenv(HTTP2_ENVIRONMENT_VARIABLE));
    }

}
