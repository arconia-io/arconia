package io.arconia.dev.services.ollama;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import io.arconia.core.annotations.Incubating;
import io.arconia.dev.services.api.config.DevServicesProperties;
import io.arconia.dev.services.api.config.ResourceMapping;
import io.arconia.dev.services.api.config.ReuseStrategy;
import io.arconia.dev.services.api.config.VolumeMapping;

/**
 * Properties for the Ollama Dev Services.
 */
@Incubating
@ConfigurationProperties(prefix = OllamaDevServicesProperties.CONFIG_PREFIX)
public class OllamaDevServicesProperties implements DevServicesProperties {

    public static final String CONFIG_PREFIX = "arconia.dev.services.ollama";

    /**
     * Whether the dev service is enabled.
     */
    private boolean enabled = true;

    /**
     * Full name of the container image used in the dev service.
     */
    private String imageName = "ollama/ollama:0.40.19";

    /**
     * Environment variables to set in the service.
     */
    private Map<String,String> environment = new HashMap<>();

    /**
     * Additional hostnames the dev service container is reachable by on the shared network,
     * next to the name of the dev service. Only applicable when the shared network is enabled.
     */
    private List<String> networkAliases = new ArrayList<>();

    /**
     * Fixed port for exposing the Ollama inference service port to the host.
     * When it's 0 (default), a random available port is assigned dynamically.
     */
    private int port = 0;

    /**
     * Resources from the classpath or host filesystem to copy into the container.
     * They can be files or directories that will be copied to the specified
     * destination path inside the container at startup and are immutable (read-only).
     */
    private List<ResourceMapping> resources = new ArrayList<>();

    /**
     * Strategy for reusing a running container for the dev service across applications or restarts.
     * Only applicable in dev mode.
     */
    private ReuseStrategy reuseStrategy = ReuseStrategy.FRAMEWORK;

    /**
     * Maximum waiting time for the service to start, counted from the container start.
     */
    private Duration startupTimeout = Duration.ofMinutes(2);

    /**
     * Files or directories to mount from the host filesystem into the container.
     * They are mounted at the specified destination path inside the container
     * at startup and are mutable (read-write). Changes in either the host
     * or the container will be immediately reflected in the other.
     */
    private List<VolumeMapping> volumes = new ArrayList<>();

    /**
     * Whether to ignore an Ollama native service available on the host,
     * but always use the container instead.
     */
    private boolean ignoreNativeService = false;

    /**
     * Names of the models to pull into the Ollama service the application uses, such as `qwen3:0.6b`,
     * for the Spring AI OpenAI integration, which can't pull models. They are pulled in the order they
     * are declared. When empty (default), no model is pulled.
     */
    private List<String> models = new ArrayList<>();

    /**
     * Maximum waiting time for each model to be pulled. A model the dev service already has is not pulled again.
     */
    private Duration pullTimeout = Duration.ofMinutes(5);

    /**
     * The compatibility with the Spring AI OpenAI client.
     */
    private OpenaiCompatibility openaiCompatibility = new OpenaiCompatibility();

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    @Override
    public String getImageName() {
        return imageName;
    }

    public void setImageName(String imageName) {
        this.imageName = imageName;
    }

    @Override
    public Map<String, String> getEnvironment() {
        return environment;
    }

    public void setEnvironment(Map<String, String> environment) {
        this.environment = environment;
    }

    @Override
    public List<String> getNetworkAliases() {
        return networkAliases;
    }

    public void setNetworkAliases(List<String> networkAliases) {
        this.networkAliases = networkAliases;
    }

    @Override
    public int getPort() {
        return port;
    }

    public void setPort(int port) {
        this.port = port;
    }

    @Override
    public List<ResourceMapping> getResources() {
        return resources;
    }

    public void setResources(List<ResourceMapping> resources) {
        this.resources = resources;
    }

    @Override
    public ReuseStrategy getReuseStrategy() {
        return reuseStrategy;
    }

    public void setReuseStrategy(ReuseStrategy reuseStrategy) {
        this.reuseStrategy = reuseStrategy;
    }

    @Override
    public Duration getStartupTimeout() {
        return startupTimeout;
    }

    public void setStartupTimeout(Duration startupTimeout) {
        this.startupTimeout = startupTimeout;
    }

    @Override
    public List<VolumeMapping> getVolumes() {
        return volumes;
    }

    public void setVolumes(List<VolumeMapping> volumes) {
        this.volumes = volumes;
    }

    public boolean isIgnoreNativeService() {
        return ignoreNativeService;
    }

    public void setIgnoreNativeService(boolean ignoreNativeService) {
        this.ignoreNativeService = ignoreNativeService;
    }

    public List<String> getModels() {
        return models;
    }

    public void setModels(List<String> models) {
        this.models = models;
    }

    public Duration getPullTimeout() {
        return pullTimeout;
    }

    public void setPullTimeout(Duration pullTimeout) {
        this.pullTimeout = pullTimeout;
    }

    public OpenaiCompatibility getOpenaiCompatibility() {
        return openaiCompatibility;
    }

    public void setOpenaiCompatibility(OpenaiCompatibility openaiCompatibility) {
        this.openaiCompatibility = openaiCompatibility;
    }

    public static class OpenaiCompatibility {

        /**
         * Whether to configure the Spring AI OpenAI client to use the OpenAI-compatible API exposed by the dev service,
         * when the Spring AI OpenAI module is on the classpath.
         */
        private boolean enabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

    }
}
