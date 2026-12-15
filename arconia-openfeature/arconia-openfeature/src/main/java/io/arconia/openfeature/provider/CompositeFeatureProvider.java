package io.arconia.openfeature.provider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import dev.openfeature.sdk.Awaitable;
import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.ErrorCode;
import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.EventDetails;
import dev.openfeature.sdk.EventProvider;
import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.Hook;
import dev.openfeature.sdk.Metadata;
import dev.openfeature.sdk.OpenFeatureAPI;
import dev.openfeature.sdk.ProviderEvaluation;
import dev.openfeature.sdk.ProviderEvent;
import dev.openfeature.sdk.ProviderEventDetails;
import dev.openfeature.sdk.ProviderState;
import dev.openfeature.sdk.TrackingEventDetails;
import dev.openfeature.sdk.Value;
import dev.openfeature.sdk.exceptions.FatalError;
import dev.openfeature.sdk.exceptions.FlagNotFoundError;
import dev.openfeature.sdk.exceptions.GeneralError;
import dev.openfeature.sdk.exceptions.OpenFeatureError;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.Assert;

/**
 * A {@link FeatureProvider} that chains several providers: a flag gets its value from the
 * first provider, in the given order, that knows it.
 * <p>
 * Each provider keeps its own lifecycle. The composite registers it with the OpenFeature
 * API under a domain named after the provider, so the API initializes it, tracks its state,
 * and delivers its events on its own. A provider that fails to initialize doesn't stop the
 * others, and it can recover later.
 * <p>
 * The composite reports the worst state among its providers. It only reports a fatal error
 * when every provider does, since flags are still served as long as one provider works.
 * <p>
 * The hooks of every provider run at each evaluation, whichever provider supplies the value.
 */
public final class CompositeFeatureProvider extends EventProvider {

    /**
     * Name of the provider.
     */
    public static final String NAME = "composite";

    private static final Logger logger = LoggerFactory.getLogger(CompositeFeatureProvider.class);

    private static final Metadata METADATA = () -> NAME;

    private final OpenFeatureAPI api;

    private final List<Member> members;

    @SuppressWarnings("rawtypes")
    private final List<Hook> hooks;

    private final AtomicReference<ProviderState> state = new AtomicReference<>(ProviderState.NOT_READY);

    /**
     * Creates a composite of the given providers, consulted in the given order, for the API
     * it is going to be registered with.
     */
    public CompositeFeatureProvider(OpenFeatureAPI api, List<FeatureProvider> providers) {
        Assert.notNull(api, "api cannot be null");
        Assert.notEmpty(providers, "providers cannot be null or empty");
        this.api = api;
        this.members = providers.stream()
                .map(provider -> {
                    String name = FeatureProviderSelector.getName(provider);
                    return new Member(name, provider, api.getClient(name));
                })
                .toList();
        this.hooks = members.stream().flatMap(member -> member.provider().getProviderHooks().stream()).toList();
    }

    @Override
    public Metadata getMetadata() {
        return METADATA;
    }

    /**
     * Names of the chained providers, in the order they are consulted.
     */
    public List<String> getProviderNames() {
        return members.stream().map(Member::name).toList();
    }

    /**
     * State of each chained provider, by name, in the order they are consulted.
     */
    public Map<String, ProviderState> getProviderStates() {
        Map<String, ProviderState> states = new LinkedHashMap<>();
        for (Member member : members) {
            states.put(member.name(), member.client().getProviderState());
        }
        return states;
    }

    @Override
    @SuppressWarnings("rawtypes")
    public List<Hook> getProviderHooks() {
        return hooks;
    }

    @Override
    public void initialize(EvaluationContext evaluationContext) {
        List<String> failures = new ArrayList<>();
        for (Member member : members) {
            try {
                api.setProviderAndWait(member.name(), member.provider());
            } catch (OpenFeatureError ex) {
                failures.add("'%s' (%s)".formatted(member.name(), ex.getMessage()));
            }
        }

        ProviderState current = aggregateState();
        state.set(current);
        for (Member member : members) {
            for (ProviderEvent event : ProviderEvent.values()) {
                member.client().on(event, details -> onProviderEvent(event, details));
            }
        }

        if (!failures.isEmpty()) {
            String message = "OpenFeature providers that failed to initialize: " + String.join(", ", failures);
            throw current == ProviderState.FATAL ? new FatalError(message) : new GeneralError(message);
        }
    }

    @Override
    public ProviderEvaluation<Boolean> getBooleanEvaluation(String key, Boolean defaultValue, EvaluationContext context) {
        return evaluate(key, provider -> provider.getBooleanEvaluation(key, defaultValue, context));
    }

    @Override
    public ProviderEvaluation<String> getStringEvaluation(String key, String defaultValue, EvaluationContext context) {
        return evaluate(key, provider -> provider.getStringEvaluation(key, defaultValue, context));
    }

    @Override
    public ProviderEvaluation<Integer> getIntegerEvaluation(String key, Integer defaultValue, EvaluationContext context) {
        return evaluate(key, provider -> provider.getIntegerEvaluation(key, defaultValue, context));
    }

    @Override
    public ProviderEvaluation<Double> getDoubleEvaluation(String key, Double defaultValue, EvaluationContext context) {
        return evaluate(key, provider -> provider.getDoubleEvaluation(key, defaultValue, context));
    }

    @Override
    public ProviderEvaluation<Long> getLongEvaluation(String key, Long defaultValue, EvaluationContext context) {
        return evaluate(key, provider -> provider.getLongEvaluation(key, defaultValue, context));
    }

    @Override
    public ProviderEvaluation<Value> getObjectEvaluation(String key, Value defaultValue, EvaluationContext context) {
        return evaluate(key, provider -> provider.getObjectEvaluation(key, defaultValue, context));
    }

    @Override
    public void track(String eventName, EvaluationContext context, TrackingEventDetails details) {
        for (Member member : members) {
            if (isSkipped(member)) {
                continue;
            }
            try {
                member.provider().track(eventName, context, details);
            } catch (RuntimeException ex) {
                // The other providers still get the event.
                logger.warn("OpenFeature provider '{}' failed to track '{}': {}", member.name(), eventName, ex.getMessage());
            }
        }
    }

    /**
     * Asks each provider in turn, moving to the next one when a provider doesn't know the
     * flag. Any other outcome, including an error, is the result of the evaluation.
     */
    private <T> ProviderEvaluation<T> evaluate(String key, Function<FeatureProvider, ProviderEvaluation<T>> evaluation) {
        for (Member member : members) {
            if (isSkipped(member)) {
                continue;
            }
            try {
                ProviderEvaluation<T> result = evaluation.apply(member.provider());
                if (result.getErrorCode() != ErrorCode.FLAG_NOT_FOUND) {
                    return result;
                }
            } catch (FlagNotFoundError ex) {
                // The next provider may know the flag.
            }
        }
        throw new FlagNotFoundError("Flag '%s' is not known to any of the providers: %s".formatted(key, String.join(", ", getProviderNames())));
    }

    /**
     * A provider that is not ready, or that reports a fatal error, is left out, as the SDK
     * does for a provider on its own.
     */
    private static boolean isSkipped(Member member) {
        ProviderState memberState = member.client().getProviderState();
        return memberState == ProviderState.NOT_READY || memberState == ProviderState.FATAL;
    }

    /**
     * Passes on the change of state of a provider when it changes the state of the composite,
     * and every change of the flags. The events arrive on several threads, so they are handled
     * one at a time, and each change of state is applied before the next event is handled:
     * the composite could otherwise end up with an older state.
     */
    private synchronized void onProviderEvent(ProviderEvent event, EventDetails details) {
        if (event == ProviderEvent.PROVIDER_CONFIGURATION_CHANGED) {
            emitProviderConfigurationChanged(ProviderEventDetails.builder()
                    .flagsChanged(details.getFlagsChanged())
                    .message(details.getMessage())
                    .eventMetadata(details.getEventMetadata())
                    .build());
            return;
        }

        ProviderState current = aggregateState();
        if (state.getAndSet(current) == current) {
            return;
        }
        logger.debug("The state of the composite OpenFeature provider is now {}, after '{}' reported {}", current, details.getProviderName(), event);
        ProviderEventDetails.ProviderEventDetailsBuilder<?, ?> eventDetails = ProviderEventDetails.builder().message(details.getMessage());
        Awaitable applied = switch (current) {
            case READY -> emitProviderReady(eventDetails.build());
            case STALE -> emitProviderStale(eventDetails.build());
            case FATAL -> emitProviderError(eventDetails.errorCode(ErrorCode.PROVIDER_FATAL).build());
            default -> emitProviderError(eventDetails.errorCode(ErrorCode.GENERAL).build());
        };
        applied.await();
    }

    private ProviderState aggregateState() {
        List<ProviderState> states = members.stream().map(member -> member.client().getProviderState()).toList();
        if (states.stream().allMatch(ProviderState.FATAL::equals)) {
            return ProviderState.FATAL;
        }
        if (states.stream().anyMatch(memberState -> memberState != ProviderState.READY && memberState != ProviderState.STALE)) {
            return ProviderState.ERROR;
        }
        return states.contains(ProviderState.STALE) ? ProviderState.STALE : ProviderState.READY;
    }

    private record Member(String name, FeatureProvider provider, Client client) {}

}
