package io.arconia.opentelemetry.autoconfigure.exporter.otlp;

import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * Configuration properties for exporting the telemetry data of a signal using OTLP. A property
 * that is not set takes the value of the property with the same name that is common to all signals.
 */
public class OtlpExporterConfig {

    /**
     * The endpoint to which the telemetry data of this signal will be sent, used as it is. When not set, the common endpoint is used.
     */
    @Nullable
    private URI endpoint;

    /**
     * The maximum waiting time for the exporter to send each telemetry batch.
     */
    @Nullable
    private Duration timeout;

    /**
     * The maximum waiting time for the exporter to establish a connection to the endpoint.
     */
    @Nullable
    private Duration connectTimeout;

    /**
     * Transport protocol to use for OTLP requests.
     */
    @Nullable
    private Protocol protocol;

    /**
     * Compression type to use for OTLP requests.
     */
    @Nullable
    private Compression compression;

    /**
     * Configuration for retrying failed requests.
     */
    @NestedConfigurationProperty
    private final SignalRetryConfig retry = new SignalRetryConfig();

    /**
     * Configuration for securing the connection with TLS.
     */
    @NestedConfigurationProperty
    private final SslConfig ssl = new SslConfig();

    /**
     * Configuration for connecting through an HTTP proxy.
     */
    @NestedConfigurationProperty
    private final ProxyConfig proxy = new ProxyConfig();

    /**
     * Additional headers to include in each request to the endpoint.
     */
    private Map<String, String> headers = new LinkedHashMap<>();

    /**
     * Whether to generate metrics for the exporter itself. The metrics follow the OpenTelemetry Semantic Conventions for SDK metrics (otel.sdk.*), which are still in development.
     */
    @Nullable
    private Boolean metrics;

    @Nullable
    public URI getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(URI endpoint) {
        this.endpoint = endpoint;
    }

    @Nullable
    public Duration getTimeout() {
        return timeout;
    }

    public void setTimeout(Duration timeout) {
        this.timeout = timeout;
    }

    @Nullable
    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(Duration connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    @Nullable
    public Protocol getProtocol() {
        return protocol;
    }

    public void setProtocol(Protocol protocol) {
        this.protocol = protocol;
    }

    @Nullable
    public Compression getCompression() {
        return compression;
    }

    public void setCompression(Compression compression) {
        this.compression = compression;
    }

    public SignalRetryConfig getRetry() {
        return retry;
    }

    public SslConfig getSsl() {
        return ssl;
    }

    public ProxyConfig getProxy() {
        return proxy;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public void setHeaders(Map<String, String> headers) {
        this.headers = headers;
    }

    @Nullable
    public Boolean isMetrics() {
        return metrics;
    }

    public void setMetrics(Boolean metrics) {
        this.metrics = metrics;
    }

}
