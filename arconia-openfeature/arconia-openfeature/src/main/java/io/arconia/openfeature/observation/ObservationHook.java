package io.arconia.openfeature.observation;

import java.util.Map;
import java.util.Optional;

import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.FlagEvaluationDetails;
import dev.openfeature.sdk.Hook;
import dev.openfeature.sdk.HookContext;
import dev.openfeature.sdk.Metadata;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;

import org.jspecify.annotations.Nullable;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Incubating;

/**
 * A {@link Hook} that observes each flag evaluation with the Micrometer Observation API.
 * <p>
 * The observation is in scope while the flag is evaluated, so that what the other hooks and
 * the provider observe in the meantime is part of it. The OpenFeature SDK runs every stage
 * of an evaluation on the thread that asked for it, so the scope is opened and closed on
 * the same thread.
 */
@Incubating
public final class ObservationHook implements Hook<Object> {

    private static final String OBSERVATION_KEY = ObservationHook.class.getName() + ".observation";

    private static final String SCOPE_KEY = ObservationHook.class.getName() + ".scope";

    private static final FeatureFlagEvaluationObservationConvention DEFAULT_CONVENTION = new DefaultFeatureFlagEvaluationObservationConvention();

    private final ObservationRegistry observationRegistry;

    private final FeatureFlagEvaluationObservationConvention defaultConvention;

    @Nullable
    private final FeatureFlagEvaluationObservationConvention customConvention;

    public ObservationHook(ObservationRegistry observationRegistry) {
        this(observationRegistry, DEFAULT_CONVENTION, null);
    }

    /**
     * The default convention applies unless a custom one is given, or one is registered with
     * the observation registry.
     */
    public ObservationHook(ObservationRegistry observationRegistry, FeatureFlagEvaluationObservationConvention defaultConvention,
            @Nullable FeatureFlagEvaluationObservationConvention customConvention) {
        Assert.notNull(observationRegistry, "observationRegistry cannot be null");
        Assert.notNull(defaultConvention, "defaultConvention cannot be null");
        this.observationRegistry = observationRegistry;
        this.defaultConvention = defaultConvention;
        this.customConvention = customConvention;
    }

    @Override
    public Optional<EvaluationContext> before(HookContext<Object> hookContext, Map<String, Object> hints) {
        Metadata providerMetadata = hookContext.getProviderMetadata();
        // The context is only created when the evaluation is observed.
        Observation observation = FeatureFlagEvaluationObservationDocumentation.EVALUATION
                .observation(customConvention, defaultConvention, () -> new FeatureFlagEvaluationObservationContext(hookContext.getFlagKey(),
                        providerMetadata != null ? providerMetadata.getName() : null), observationRegistry)
                .start();
        hookContext.getHookData().set(OBSERVATION_KEY, observation);
        hookContext.getHookData().set(SCOPE_KEY, observation.openScope());
        return Optional.empty();
    }

    @Override
    public void error(HookContext<Object> hookContext, Exception error, Map<String, Object> hints) {
        Observation observation = hookContext.getHookData().get(OBSERVATION_KEY, Observation.class);
        observation.error(error);
    }

    @Override
    public void finallyAfter(HookContext<Object> hookContext, FlagEvaluationDetails<Object> details, Map<String, Object> hints) {
        Observation.Scope scope = hookContext.getHookData().get(SCOPE_KEY, Observation.Scope.class);
        scope.close();

        Observation observation = hookContext.getHookData().get(OBSERVATION_KEY, Observation.class);
        if (observation.getContext() instanceof FeatureFlagEvaluationObservationContext context) {
            context.setDetails(details);
            EvaluationContext evaluationContext = hookContext.getCtx();
            context.setTargetingKey(evaluationContext.getTargetingKey());
        }
        observation.stop();
    }

}
