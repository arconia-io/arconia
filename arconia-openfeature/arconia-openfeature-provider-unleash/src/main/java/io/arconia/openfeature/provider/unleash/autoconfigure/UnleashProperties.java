package io.arconia.openfeature.provider.unleash.autoconfigure;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

/**
 * Configuration properties for the Unleash provider.
 */
@ConfigurationProperties(prefix = UnleashProperties.CONFIG_PREFIX)
public class UnleashProperties {

    public static final String CONFIG_PREFIX = "arconia.openfeature.unleash";

    /**
     * Whether the Unleash provider is enabled.
     */
    private boolean enabled = true;

    /**
     * URL of the Unleash API, ending in "/api".
     */
    private URI url = URI.create("http://localhost:4242/api");

    /**
     * Token for the client API of Unleash.
     */
    @Nullable
    private String apiToken;

    /**
     * Name of the application, as shown in Unleash. Defaults to the name of the Spring application.
     */
    @Nullable
    private String appName;

    /**
     * What identifies this instance of the application in Unleash. Defaults to the name of the host.
     */
    @Nullable
    private String instanceId;

    /**
     * Environment added to the Unleash context of each evaluation.
     */
    @Nullable
    private String environment;

    /**
     * Project to fetch the feature flags of. By default, they are fetched from every project the API token gives access to.
     */
    @Nullable
    private String projectName;

    /**
     * Only fetch the feature flags whose name starts with this prefix.
     */
    @Nullable
    private String namePrefix;

    /**
     * Additional HTTP headers to send with every request to Unleash, for example for a proxy in front of it.
     */
    private Map<String, String> headers = new LinkedHashMap<>();

    /**
     * Timeout to establish a connection to Unleash.
     */
    private Duration connectTimeout = Duration.ofSeconds(5);

    /**
     * Timeout for receiving a response from Unleash.
     */
    private Duration readTimeout = Duration.ofSeconds(10);

    /**
     * How often the feature flags are fetched from Unleash.
     */
    private Duration fetchInterval = Duration.ofSeconds(15);

    /**
     * How long Unleash can be unreachable before the provider reports an error. Until then, the feature flags are reported as stale.
     */
    private Duration gracePeriod = Duration.ofMinutes(1);

    /**
     * Largest response with feature flags accepted from Unleash. A larger response is treated as a failure to fetch the flags.
     */
    private DataSize maxResponseSize = DataSize.ofMegabytes(4);

    /**
     * File where the feature flags last received from Unleash are kept, to serve them when the application starts while Unleash can't be reached. By default, no backup is kept.
     */
    @Nullable
    private Path backupFile;

    /**
     * Usage metrics sent to Unleash.
     */
    private final Metrics metrics = new Metrics();

    private final Observations observations = new Observations();

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public URI getUrl() {
        return url;
    }

    public void setUrl(URI url) {
        this.url = url;
    }

    @Nullable
    public String getApiToken() {
        return apiToken;
    }

    public void setApiToken(@Nullable String apiToken) {
        this.apiToken = apiToken;
    }

    @Nullable
    public String getAppName() {
        return appName;
    }

    public void setAppName(@Nullable String appName) {
        this.appName = appName;
    }

    @Nullable
    public String getInstanceId() {
        return instanceId;
    }

    public void setInstanceId(@Nullable String instanceId) {
        this.instanceId = instanceId;
    }

    @Nullable
    public String getEnvironment() {
        return environment;
    }

    public void setEnvironment(@Nullable String environment) {
        this.environment = environment;
    }

    @Nullable
    public String getProjectName() {
        return projectName;
    }

    public void setProjectName(@Nullable String projectName) {
        this.projectName = projectName;
    }

    @Nullable
    public String getNamePrefix() {
        return namePrefix;
    }

    public void setNamePrefix(@Nullable String namePrefix) {
        this.namePrefix = namePrefix;
    }

    public Map<String, String> getHeaders() {
        return headers;
    }

    public void setHeaders(Map<String, String> headers) {
        this.headers = headers;
    }

    public Duration getConnectTimeout() {
        return connectTimeout;
    }

    public void setConnectTimeout(Duration connectTimeout) {
        this.connectTimeout = connectTimeout;
    }

    public Duration getReadTimeout() {
        return readTimeout;
    }

    public void setReadTimeout(Duration readTimeout) {
        this.readTimeout = readTimeout;
    }

    public Duration getFetchInterval() {
        return fetchInterval;
    }

    public void setFetchInterval(Duration fetchInterval) {
        this.fetchInterval = fetchInterval;
    }

    public Duration getGracePeriod() {
        return gracePeriod;
    }

    public void setGracePeriod(Duration gracePeriod) {
        this.gracePeriod = gracePeriod;
    }

    public DataSize getMaxResponseSize() {
        return maxResponseSize;
    }

    public void setMaxResponseSize(DataSize maxResponseSize) {
        this.maxResponseSize = maxResponseSize;
    }

    @Nullable
    public Path getBackupFile() {
        return backupFile;
    }

    public void setBackupFile(@Nullable Path backupFile) {
        this.backupFile = backupFile;
    }

    public Metrics getMetrics() {
        return metrics;
    }

    public Observations getObservations() {
        return observations;
    }

    public static class Metrics {

        /**
         * Whether the application registers with Unleash and tells it how often each feature flag is evaluated.
         */
        private boolean enabled = true;

        /**
         * How often the usage of the feature flags is sent to Unleash.
         */
        private Duration interval = Duration.ofSeconds(60);

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public Duration getInterval() {
            return interval;
        }

        public void setInterval(Duration interval) {
            this.interval = interval;
        }

    }

    public static class Observations {

        /**
         * Whether the requests to Unleash are observed like other HTTP calls, with metrics and
         * traces. Off by default, since the provider calls Unleash every few seconds.
         */
        private boolean enabled = false;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

    }

}
