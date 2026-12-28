package io.arconia.openfeature.provider.unleash;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import dev.openfeature.sdk.ErrorCode;
import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.EventProvider;
import dev.openfeature.sdk.Metadata;
import dev.openfeature.sdk.ProviderEvaluation;
import dev.openfeature.sdk.ProviderEventDetails;
import dev.openfeature.sdk.Reason;
import dev.openfeature.sdk.Value;
import dev.openfeature.sdk.exceptions.FatalError;
import dev.openfeature.sdk.exceptions.GeneralError;
import dev.openfeature.sdk.exceptions.InvalidContextError;
import dev.openfeature.sdk.exceptions.TypeMismatchError;

import io.getunleash.engine.MetricsBucket;
import io.micrometer.observation.ObservationRegistry;
import io.getunleash.engine.Payload;
import io.getunleash.engine.UnleashEngine;
import io.getunleash.engine.VariantDef;
import io.getunleash.engine.YggdrasilInvalidInputException;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.Assert;
import org.springframework.util.StringUtils;
import org.springframework.util.unit.DataSize;
import org.springframework.web.client.RestClient;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import io.arconia.core.ArconiaVersion;
import io.arconia.core.annotations.Internal;
import io.arconia.openfeature.provider.unleash.FetchResult.Failed;
import io.arconia.openfeature.provider.unleash.FetchResult.NotModified;
import io.arconia.openfeature.provider.unleash.FetchResult.Updated;

/**
 * A {@link dev.openfeature.sdk.FeatureProvider} for Unleash.
 * <p>
 * The provider fetches the feature flags from Unleash at a regular interval and evaluates
 * them in memory, so evaluating a flag never calls Unleash. When Unleash can't be reached,
 * the provider keeps serving the last flags it received, and recovers on its own when
 * Unleash is reachable again. With a backup file, it also has flags to serve when it starts
 * while Unleash can't be reached: the last ones it received before.
 * <p>
 * A boolean evaluation tells whether the flag is enabled. Any other evaluation returns the
 * variant of the flag: its payload, converted to the requested type, or its name when it
 * has no payload.
 */
public final class UnleashFeatureProvider extends EventProvider {

    /**
     * Name of the provider.
     */
    public static final String NAME = "unleash";

    private static final Logger logger = LoggerFactory.getLogger(UnleashFeatureProvider.class);

    private static final Metadata METADATA = () -> NAME;

    private static final String SDK_NAME = "arconia-openfeature-provider-unleash";

    private final UnleashEngine engine = new UnleashEngine();

    private final JsonMapper jsonMapper = new JsonMapper();

    private final UnleashApiClient client;

    private final UnleashContextMapper contextMapper;

    private final Duration fetchInterval;

    private final Duration gracePeriod;

    private final Clock clock;

    @Nullable
    private final FlagsBackup backup;

    private final String appName;

    private final String instanceId;

    private final String sdkVersion;

    private final boolean metricsEnabled;

    private final Duration metricsInterval;

    /**
     * Most fetches skipped in a row when backing off, so that the time between two fetches
     * stays within about five minutes.
     */
    private final int maxSkips;

    // Only read and written by the thread that fetches the flags.
    private int failuresInARow;

    private int skips;

    // Only read and written by the thread that reports the usage.
    private boolean registered;

    @Nullable
    private volatile Instant started;

    // Until the first fetch succeeds, the flags are not available. The fetches at a regular
    // interval only start once the first one is done, which sets the state.
    private volatile SyncState state = new Unavailable();

    @Nullable
    private volatile String etag;

    @Nullable
    private volatile ScheduledExecutorService scheduler;

    /**
     * Whether the provider was shut down, which can happen while the first fetch still runs in
     * the background. The scheduler is published before this is read, and this is set before
     * the scheduler is read, so one of the two methods always stops the scheduler.
     */
    private volatile boolean shutDown;

    private UnleashFeatureProvider(Builder builder) {
        Assert.notNull(builder.restClientBuilder, "restClientBuilder cannot be null");
        Assert.hasText(builder.appName, "appName cannot be null or empty");
        Assert.hasText(builder.instanceId, "instanceId cannot be null or empty");
        Assert.isTrue(builder.fetchInterval.toMillis() > 0, "fetchInterval must be at least one millisecond");
        Assert.isTrue(!builder.gracePeriod.isNegative(), "gracePeriod cannot be negative");
        Assert.notNull(builder.clock, "clock cannot be null");

        Assert.isTrue(builder.metricsInterval.toMillis() > 0, "metricsInterval must be at least one millisecond");
        Assert.isTrue(builder.maxResponseSize.toBytes() > 0 && builder.maxResponseSize.toBytes() < Integer.MAX_VALUE,
                "maxResponseSize must be between one byte and 2GB");

        String version = ArconiaVersion.getVersion();
        this.appName = builder.appName;
        this.instanceId = builder.instanceId;
        this.sdkVersion = SDK_NAME + ":" + (version != null ? version : "development");
        this.metricsEnabled = builder.metricsEnabled;
        this.metricsInterval = builder.metricsInterval;
        RestClient.Builder restClientBuilder = builder.restClientBuilder.clone();
        if (!builder.observationsEnabled) {
            restClientBuilder.observationRegistry(ObservationRegistry.NOOP);
        }
        RestClient restClient = restClientBuilder
                .defaultHeader("UNLEASH-APPNAME", builder.appName)
                .defaultHeader("UNLEASH-INSTANCEID", builder.instanceId)
                .defaultHeader("UNLEASH-CONNECTION-ID", UUID.randomUUID().toString())
                .defaultHeader("UNLEASH-SDK", sdkVersion)
                .defaultHeader("Unleash-Client-Spec", UnleashEngine.getSpecVersion())
                .build();
        this.client = new UnleashApiClient(restClient, builder.projectName, builder.namePrefix, builder.fetchInterval, builder.metricsInterval,
                (int) builder.maxResponseSize.toBytes());
        this.contextMapper = new UnleashContextMapper(builder.appName, builder.environment, builder.clock);
        this.fetchInterval = builder.fetchInterval;
        this.maxSkips = (int) (builder.longestBackOff.toMillis() / builder.fetchInterval.toMillis());
        this.gracePeriod = builder.gracePeriod;
        this.clock = builder.clock;
        this.backup = builder.backupFile != null ? new FlagsBackup(builder.backupFile) : null;
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public Metadata getMetadata() {
        return METADATA;
    }

    /**
     * The feature flags the provider last received from Unleash.
     */
    @Internal
    public List<UnleashFlag> getFlags() {
        return engine.listKnownToggles().stream()
                .map(flag -> new UnleashFlag(flag.getName(), flag.getProject(), flag.getType().orElse(null), flag.isEnabled()))
                .toList();
    }

    /**
     * Fetches the feature flags for the first time and starts fetching them at a regular
     * interval. When the first fetch fails, the provider keeps trying in the background,
     * unless Unleash rejected the API token. Until then, it serves the feature flags of the
     * backup file, if there is one, and otherwise none.
     */
    @Override
    public void initialize(EvaluationContext evaluationContext) {
        started = clock.instant();
        String failure = switch (client.fetchFeatures(null)) {
            case Updated updated -> load(updated);
            case NotModified notModified -> null;
            case Failed failed -> {
                if (failed.tokenRejected()) {
                    throw new FatalError(failed.reason());
                }
                yield failed.reason();
            }
        };

        ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "unleash-sync");
            thread.setDaemon(true);
            return thread;
        });
        executor.scheduleWithFixedDelay(this::fetch, fetchInterval.toMillis(), fetchInterval.toMillis(), TimeUnit.MILLISECONDS);
        if (metricsEnabled) {
            executor.scheduleWithFixedDelay(this::reportUsage, 0, metricsInterval.toMillis(), TimeUnit.MILLISECONDS);
        }
        scheduler = executor;
        if (shutDown) {
            executor.shutdownNow();
            return;
        }

        if (failure == null) {
            state = new Ready();
            logger.info("Fetched {} feature flags from Unleash", engine.listKnownToggles().size());
        } else if (restoreBackup()) {
            // The next fetch that fails reports the flags as stale, as when Unleash becomes
            // unreachable later on.
            state = new Ready();
            logger.warn("The feature flags could not be fetched from Unleash, serving the {} of the backup file {}: {}",
                    engine.listKnownToggles().size(), backup != null ? backup.getFile() : null, failure);
        } else {
            state = new Unavailable();
            throw new GeneralError("The feature flags could not be fetched from Unleash: " + failure);
        }
    }

    /**
     * Loads the feature flags of the backup file into the engine, if there is one that can
     * be read. Returns whether they were loaded.
     */
    private boolean restoreBackup() {
        if (backup == null) {
            return false;
        }
        String features = backup.read();
        if (features == null) {
            return false;
        }
        String failure = apply(features);
        if (failure != null) {
            logger.warn("The backup of the feature flags at {} is ignored: it holds feature flags that cannot be read", backup.getFile());
            return false;
        }
        return true;
    }

    @Override
    public void shutdown() {
        shutDown = true;
        ScheduledExecutorService executor = scheduler;
        if (executor != null) {
            executor.shutdownNow();
        }
        super.shutdown();
    }

    @Override
    public ProviderEvaluation<Boolean> getBooleanEvaluation(String key, Boolean defaultValue, EvaluationContext context) {
        Boolean enabled;
        try {
            enabled = engine.isEnabled(key, contextMapper.map(context)).value;
        } catch (YggdrasilInvalidInputException ex) {
            throw new InvalidContextError(ex.getMessage());
        }
        if (enabled == null) {
            return unknown(key, defaultValue);
        }
        return ProviderEvaluation.<Boolean>builder().value(enabled).reason(Reason.UNKNOWN.name()).build();
    }

    @Override
    public ProviderEvaluation<String> getStringEvaluation(String key, String defaultValue, EvaluationContext context) {
        return evaluateVariant(key, defaultValue, context, (variant, payload) -> payload != null ? payload.getValue() : variant.getName());
    }

    @Override
    public ProviderEvaluation<Integer> getIntegerEvaluation(String key, Integer defaultValue, EvaluationContext context) {
        return evaluateVariant(key, defaultValue, context, (variant, payload) -> number(key, variant, payload, Integer::valueOf));
    }

    @Override
    public ProviderEvaluation<Long> getLongEvaluation(String key, Long defaultValue, EvaluationContext context) {
        return evaluateVariant(key, defaultValue, context, (variant, payload) -> number(key, variant, payload, Long::valueOf));
    }

    @Override
    public ProviderEvaluation<Double> getDoubleEvaluation(String key, Double defaultValue, EvaluationContext context) {
        return evaluateVariant(key, defaultValue, context, (variant, payload) -> number(key, variant, payload, Double::valueOf));
    }

    @Override
    public ProviderEvaluation<Value> getObjectEvaluation(String key, Value defaultValue, EvaluationContext context) {
        return evaluateVariant(key, defaultValue, context, (variant, payload) -> payload != null ? value(payload) : new Value(variant.getName()));
    }

    /**
     * Evaluates the variant of a flag. A flag that is off, or that is on but has no
     * variants, gets the default value passed by the caller.
     */
    private <T> ProviderEvaluation<T> evaluateVariant(String key, T defaultValue, EvaluationContext context, VariantConverter<T> converter) {
        VariantDef variant;
        try {
            variant = engine.getVariant(key, contextMapper.map(context)).value;
        } catch (YggdrasilInvalidInputException ex) {
            throw new InvalidContextError(ex.getMessage());
        }
        if (variant == null) {
            return unknown(key, defaultValue);
        }
        if (!Boolean.TRUE.equals(variant.isEnabled())) {
            Reason reason = Boolean.TRUE.equals(variant.isFeatureEnabled()) ? Reason.DEFAULT : Reason.DISABLED;
            return ProviderEvaluation.<T>builder().value(defaultValue).variant(variant.getName()).reason(reason.name()).build();
        }
        Payload payload = variant.getPayload() != null && variant.getPayload().getValue() != null ? variant.getPayload() : null;
        return ProviderEvaluation.<T>builder().value(converter.convert(variant, payload)).variant(variant.getName()).reason(Reason.UNKNOWN.name()).build();
    }

    private static <T> T number(String key, VariantDef variant, @Nullable Payload payload, Function<String, T> parser) {
        if (payload == null) {
            throw new TypeMismatchError("The variant '%s' of flag '%s' has no payload".formatted(variant.getName(), key));
        }
        try {
            return parser.apply(payload.getValue().strip());
        } catch (NumberFormatException ex) {
            throw new TypeMismatchError("The payload of variant '%s' of flag '%s' is not a number".formatted(variant.getName(), key));
        }
    }

    private Value value(Payload payload) {
        String text = payload.getValue();
        if ("json".equalsIgnoreCase(payload.getType())) {
            try {
                return Value.objectToValue(jsonMapper.readValue(text, Object.class));
            } catch (JacksonException | TypeMismatchError ex) {
                return new Value(text);
            }
        }
        if ("number".equalsIgnoreCase(payload.getType())) {
            return number(text.strip());
        }
        return new Value(text);
    }

    /**
     * The number as the smallest type that holds it exactly, or as text when it is not a
     * number.
     */
    private static Value number(String text) {
        try {
            return new Value(Integer.valueOf(text));
        } catch (NumberFormatException notAnInteger) {
            try {
                return new Value(Long.valueOf(text));
            } catch (NumberFormatException notALong) {
                try {
                    return new Value(Double.valueOf(text));
                } catch (NumberFormatException notANumber) {
                    return new Value(text);
                }
            }
        }
    }

    /**
     * The result for a flag Unleash doesn't know. No exception: in a chain, most evaluations
     * of the flags of another provider end here.
     */
    private static <T> ProviderEvaluation<T> unknown(String key, T defaultValue) {
        return ProviderEvaluation.<T>builder()
                .value(defaultValue)
                .errorCode(ErrorCode.FLAG_NOT_FOUND)
                .errorMessage("Flag '%s' is not known to Unleash".formatted(key))
                .reason(Reason.ERROR.name())
                .build();
    }

    private void fetch() {
        try {
            if (skips > 0) {
                skips--;
                // The grace period can end while the provider waits longer between fetches.
                if (state instanceof Stale stale) {
                    endGracePeriod(stale, stale.reason());
                }
                return;
            }
            FetchResult result = client.fetchFeatures(etag);
            if (isShutDown()) {
                // Shutting down interrupts a fetch in progress, which is not a failure of Unleash.
                return;
            }
            switch (result) {
                case Updated updated -> {
                    String failure = load(updated);
                    if (failure == null) {
                        onSuccess(true);
                    } else {
                        onFailure(failure);
                    }
                }
                case NotModified notModified -> onSuccess(false);
                case Failed failed -> {
                    backOff(failed.status());
                    onFailure(failed.reason());
                }
            }
        } catch (Throwable ex) {
            // Anything thrown here would otherwise stop the fetches for good, without a word.
            logger.warn("Fetching the feature flags from Unleash failed unexpectedly", ex);
        }
    }

    private boolean isShutDown() {
        ScheduledExecutorService executor = scheduler;
        return executor != null && executor.isShutdown();
    }

    /**
     * The application is registered again at each run until Unleash accepts it. Usage that
     * Unleash doesn't accept is not sent again.
     */
    private void reportUsage() {
        try {
            if (!registered) {
                registered = client.register(jsonMapper.writeValueAsString(registration()));
                if (registered) {
                    logger.debug("Registered the application with Unleash as '{}'", appName);
                }
            }
            MetricsBucket bucket = engine.getMetrics();
            if (bucket.getToggles().isEmpty()) {
                return;
            }
            if (!client.sendMetrics(jsonMapper.writeValueAsString(metrics(bucket)))) {
                logger.debug("Unleash did not accept the usage of {} feature flags, which is not sent again", bucket.getToggles().size());
            }
        } catch (Throwable ex) {
            // Anything thrown here would otherwise stop the reporting for good, without a word.
            logger.debug("Reporting the usage of the feature flags to Unleash failed", ex);
        }
    }

    private Map<String, Object> registration() {
        Map<String, Object> registration = identification();
        registration.put("strategies", engine.getBuiltInStrategies());
        registration.put("started", String.valueOf(started));
        registration.put("interval", metricsInterval.toMillis());
        return registration;
    }

    private Map<String, Object> metrics(MetricsBucket bucket) {
        Map<String, Object> toggles = new LinkedHashMap<>();
        bucket.getToggles().forEach((name, count) -> {
            Map<String, Object> toggle = new LinkedHashMap<>();
            toggle.put("yes", count.getYes());
            toggle.put("no", count.getNo());
            toggle.put("variants", count.getVariants());
            toggles.put(name, toggle);
        });
        Map<String, Object> usage = new LinkedHashMap<>();
        usage.put("start", String.valueOf(bucket.getStart()));
        usage.put("stop", String.valueOf(bucket.getStop()));
        usage.put("toggles", toggles);

        Map<String, Object> metrics = identification();
        metrics.put("bucket", usage);
        return metrics;
    }

    private Map<String, Object> identification() {
        Map<String, Object> identification = new LinkedHashMap<>();
        identification.put("appName", appName);
        identification.put("instanceId", instanceId);
        identification.put("sdkVersion", sdkVersion);
        identification.put("platformName", System.getProperty("java.vm.name"));
        identification.put("platformVersion", System.getProperty("java.version"));
        identification.put("yggdrasilVersion", UnleashEngine.getCoreVersion());
        identification.put("specVersion", UnleashEngine.getSpecVersion());
        return identification;
    }

    /**
     * Loads the feature flags Unleash returned into the engine, and keeps them in the backup
     * file, if there is one. Returns what went wrong, or nothing when they were loaded.
     */
    @Nullable
    private String load(Updated updated) {
        String failure = apply(updated.features());
        if (failure != null) {
            return failure;
        }
        etag = updated.etag();
        if (backup != null) {
            backup.write(updated.features());
        }
        return null;
    }

    /**
     * Gives the feature flags to the engine. Returns what went wrong, or nothing when the
     * engine took them.
     * <p>
     * The engine keeps its previous flags without saying so when it is given something it
     * can't read, so the feature flags are checked here first.
     */
    @Nullable
    private String apply(String features) {
        try {
            JsonNode response = jsonMapper.readTree(features);
            if (!response.isObject() || !response.path("features").isArray()) {
                return "Unleash returned a response without feature flags";
            }
            engine.takeState(features);
            return null;
        } catch (YggdrasilInvalidInputException | RuntimeException ex) {
            return "Unleash returned feature flags that cannot be read: " + ex.getMessage();
        }
    }

    /**
     * Skips the next fetches when Unleash answers with an error, as the Unleash SDKs do. An
     * error that won't go away on its own, such as a wrong URL, a rejected API token, or a
     * response that is too large, makes the provider wait the longest. When Unleash is overloaded or failing, the wait grows
     * with each failure in a row. A failure to reach Unleash at all doesn't change the wait.
     */
    private void backOff(int status) {
        if (status == 401 || status == 403 || status == 404 || status == Failed.TOO_LARGE) {
            skips = maxSkips;
        } else if (status == 429 || status >= 500) {
            failuresInARow++;
            skips = Math.min(failuresInARow, maxSkips);
        }
    }

    private void onSuccess(boolean changed) {
        failuresInARow = 0;
        switch (state) {
            case Ready ready -> {
                if (changed) {
                    logger.debug("The feature flags changed in Unleash");
                    emitProviderConfigurationChanged(ProviderEventDetails.builder().message("The feature flags changed").build());
                }
            }
            case Stale stale -> recovered();
            case Unavailable unavailable -> recovered();
        }
    }

    private void recovered() {
        state = new Ready();
        logger.info("Unleash is reachable again: the feature flags are up to date");
        emitProviderReady(ProviderEventDetails.builder().message("Unleash is reachable").build());
    }

    private void onFailure(String reason) {
        switch (state) {
            case Ready ready -> {
                state = new Stale(System.nanoTime(), reason);
                logger.warn("The feature flags could not be fetched from Unleash, serving the last known ones: {}", reason);
                emitProviderStale(ProviderEventDetails.builder().message(reason).build());
            }
            case Stale stale -> endGracePeriod(stale, reason);
            case Unavailable unavailable -> logger.debug("The feature flags still can't be fetched from Unleash: {}", reason);
        }
    }

    /**
     * Reports an error once the feature flags have been stale for the grace period, measured
     * with {@link System#nanoTime()}, which never jumps.
     */
    private void endGracePeriod(Stale stale, String reason) {
        Duration unreachable = Duration.ofNanos(System.nanoTime() - stale.since());
        if (unreachable.compareTo(gracePeriod) >= 0) {
            state = new Unavailable();
            logger.error("The feature flags have not been fetched from Unleash for {}: {}", unreachable, reason);
            emitProviderError(ProviderEventDetails.builder().message(reason).errorCode(ErrorCode.GENERAL).build());
        }
    }

    /**
     * Where the provider stands with fetching the feature flags.
     */
    private sealed interface SyncState {}

    private record Ready() implements SyncState {}

    /**
     * The flags are the last ones received, since a moment of {@link System#nanoTime()},
     * for the given reason.
     */
    private record Stale(long since, String reason) implements SyncState {}

    private record Unavailable() implements SyncState {}


    @FunctionalInterface
    private interface VariantConverter<T> {

        T convert(VariantDef variant, @Nullable Payload payload);

    }

    /**
     * Builder for {@link UnleashFeatureProvider}.
     */
    public static final class Builder {

        private RestClient.@Nullable Builder restClientBuilder;

        @Nullable
        private String appName;

        @Nullable
        private String instanceId;

        @Nullable
        private String environment;

        @Nullable
        private String projectName;

        @Nullable
        private String namePrefix;

        private Duration fetchInterval = Duration.ofSeconds(15);

        private Duration gracePeriod = Duration.ofMinutes(1);

        private boolean metricsEnabled = true;

        private Duration metricsInterval = Duration.ofSeconds(60);

        private DataSize maxResponseSize = DataSize.ofMegabytes(4);

        private boolean observationsEnabled;

        private Duration longestBackOff = Duration.ofMinutes(5);

        @Nullable
        private Path backupFile;

        private Clock clock = Clock.systemUTC();

        private Builder() {}

        /**
         * Sets the builder of the client that calls Unleash. It must already have the URL
         * of the Unleash API, ending in {@code /api}, and the API token, if any.
         */
        public Builder restClientBuilder(RestClient.Builder restClientBuilder) {
            this.restClientBuilder = restClientBuilder;
            return this;
        }

        /**
         * Sets the name of the application, as shown in Unleash.
         */
        public Builder appName(String appName) {
            this.appName = appName;
            return this;
        }

        /**
         * Sets what identifies this instance of the application in Unleash.
         */
        public Builder instanceId(String instanceId) {
            this.instanceId = instanceId;
            return this;
        }

        /**
         * Sets the environment added to the Unleash context of each evaluation.
         */
        public Builder environment(@Nullable String environment) {
            this.environment = environment;
            return this;
        }

        /**
         * Sets the project to fetch the feature flags of. By default, they are fetched from
         * every project the API token gives access to.
         */
        public Builder projectName(@Nullable String projectName) {
            this.projectName = projectName;
            return this;
        }

        /**
         * Only fetches the feature flags whose name starts with the given prefix.
         */
        public Builder namePrefix(@Nullable String namePrefix) {
            this.namePrefix = namePrefix;
            return this;
        }

        /**
         * Sets how often the feature flags are fetched.
         */
        public Builder fetchInterval(Duration fetchInterval) {
            this.fetchInterval = fetchInterval;
            return this;
        }

        /**
         * Sets how long Unleash can be unreachable before the provider reports an error.
         * Until then, the feature flags are reported as stale.
         */
        public Builder gracePeriod(Duration gracePeriod) {
            this.gracePeriod = gracePeriod;
            return this;
        }

        /**
         * Sets whether the provider registers the application with Unleash and tells it how
         * often each feature flag is evaluated.
         */
        public Builder metricsEnabled(boolean metricsEnabled) {
            this.metricsEnabled = metricsEnabled;
            return this;
        }

        /**
         * Sets how often the usage of the feature flags is sent to Unleash.
         */
        public Builder metricsInterval(Duration metricsInterval) {
            this.metricsInterval = metricsInterval;
            return this;
        }

        /**
         * Sets the largest response with feature flags the provider accepts from Unleash,
         * so that a response that is far too large can't use up the memory of the
         * application. A larger response is treated as a failure to fetch the flags.
         */
        public Builder maxResponseSize(DataSize maxResponseSize) {
            this.maxResponseSize = maxResponseSize;
            return this;
        }

        /**
         * Sets whether the requests to Unleash are observed like other HTTP calls, with
         * metrics and traces. They aren't by default, since the provider calls Unleash in
         * the background every few seconds.
         */
        public Builder observationsEnabled(boolean observationsEnabled) {
            this.observationsEnabled = observationsEnabled;
            return this;
        }

        /**
         * Sets the file where the provider keeps the feature flags it last received, to
         * serve them when it starts while Unleash can't be reached. By default, the provider
         * keeps no backup.
         */
        public Builder backupFile(@Nullable Path backupFile) {
            this.backupFile = backupFile;
            return this;
        }

        /**
         * Sets the clock that tells the current time to the flags that depend on it.
         */
        public Builder clock(Clock clock) {
            this.clock = clock;
            return this;
        }

        /**
         * Sets the longest time between two fetches when Unleash answers with errors. Only
         * meant for tests, which can't wait for the default five minutes.
         */
        Builder longestBackOff(Duration longestBackOff) {
            this.longestBackOff = longestBackOff;
            return this;
        }

        public UnleashFeatureProvider build() {
            return new UnleashFeatureProvider(this);
        }

    }

}
