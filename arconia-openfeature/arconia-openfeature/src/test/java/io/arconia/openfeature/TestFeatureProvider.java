package io.arconia.openfeature;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.EventProvider;
import dev.openfeature.sdk.Metadata;
import dev.openfeature.sdk.ProviderEvaluation;
import dev.openfeature.sdk.Reason;
import dev.openfeature.sdk.TrackingEventDetails;
import dev.openfeature.sdk.Value;
import dev.openfeature.sdk.exceptions.FlagNotFoundError;
import dev.openfeature.sdk.exceptions.TypeMismatchError;

import org.jspecify.annotations.Nullable;

/**
 * An in-memory provider for tests, which can fail to initialize and emit events on demand.
 */
public final class TestFeatureProvider extends EventProvider {

    private final String name;

    private final Map<String, Object> flags = new ConcurrentHashMap<>();

    private final AtomicInteger shutdowns = new AtomicInteger();

    private final List<String> trackedEvents = new CopyOnWriteArrayList<>();

    private volatile boolean trackingFails;

    @Nullable
    private volatile RuntimeException initializationFailure;

    @Nullable
    private volatile EvaluationContext lastContext;

    public TestFeatureProvider(String name) {
        this.name = name;
    }

    public TestFeatureProvider flag(String key, Object value) {
        flags.put(key, value);
        return this;
    }

    public TestFeatureProvider failingWith(RuntimeException failure) {
        initializationFailure = failure;
        return this;
    }

    /**
     * Makes the provider fail whenever it is asked to track an event.
     */
    public TestFeatureProvider failingToTrack() {
        trackingFails = true;
        return this;
    }

    /**
     * Names of the events the provider was asked to track.
     */
    public List<String> getTrackedEvents() {
        return trackedEvents;
    }

    public int getShutdowns() {
        return shutdowns.get();
    }

    @Nullable
    public EvaluationContext getLastContext() {
        return lastContext;
    }

    @Override
    public Metadata getMetadata() {
        return () -> name;
    }

    @Override
    public void initialize(EvaluationContext evaluationContext) {
        RuntimeException failure = initializationFailure;
        if (failure != null) {
            throw failure;
        }
    }

    @Override
    public void track(String eventName, EvaluationContext context, TrackingEventDetails details) {
        if (trackingFails) {
            throw new IllegalStateException("tracking is down");
        }
        trackedEvents.add(eventName);
    }

    @Override
    public void shutdown() {
        shutdowns.incrementAndGet();
        super.shutdown();
    }

    @Override
    public ProviderEvaluation<Boolean> getBooleanEvaluation(String key, Boolean defaultValue, EvaluationContext context) {
        return evaluate(key, Boolean.class, context);
    }

    @Override
    public ProviderEvaluation<String> getStringEvaluation(String key, String defaultValue, EvaluationContext context) {
        return evaluate(key, String.class, context);
    }

    @Override
    public ProviderEvaluation<Integer> getIntegerEvaluation(String key, Integer defaultValue, EvaluationContext context) {
        return evaluate(key, Integer.class, context);
    }

    @Override
    public ProviderEvaluation<Double> getDoubleEvaluation(String key, Double defaultValue, EvaluationContext context) {
        return evaluate(key, Double.class, context);
    }

    @Override
    public ProviderEvaluation<Value> getObjectEvaluation(String key, Value defaultValue, EvaluationContext context) {
        return evaluate(key, Value.class, context);
    }

    private <T> ProviderEvaluation<T> evaluate(String key, Class<T> type, EvaluationContext context) {
        lastContext = context;
        Object value = flags.get(key);
        if (value == null) {
            throw new FlagNotFoundError("Flag '%s' is not defined".formatted(key));
        }
        if (!type.isInstance(value)) {
            throw new TypeMismatchError("Flag '%s' is not a %s".formatted(key, type.getSimpleName()));
        }
        return ProviderEvaluation.<T>builder().value(type.cast(value)).reason(Reason.STATIC.name()).build();
    }

}
