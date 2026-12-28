package io.arconia.openfeature.provider.properties;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import dev.openfeature.sdk.ErrorCode;
import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.Metadata;
import dev.openfeature.sdk.ProviderEvaluation;
import dev.openfeature.sdk.Reason;
import dev.openfeature.sdk.Value;
import dev.openfeature.sdk.exceptions.TypeMismatchError;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Internal;
import io.arconia.openfeature.context.EvaluationContextAttributes;
import io.arconia.openfeature.provider.properties.FlagCondition.ApplicationVersionCondition;
import io.arconia.openfeature.provider.properties.FlagCondition.AttributeCondition;
import io.arconia.openfeature.provider.properties.FlagCondition.PeriodCondition;
import io.arconia.openfeature.provider.properties.FlagDefinition.BooleanFlag;
import io.arconia.openfeature.provider.properties.FlagDefinition.ValueFlag;

/**
 * A {@link FeatureProvider} that serves the flags defined in the configuration of the
 * application.
 * <p>
 * A flag is on when it is enabled and all its conditions hold. A boolean flag is then
 * true, and a value flag has its value, converted to the type the caller asks for.
 * When a flag is off, a boolean flag is false and a value flag gets the default value
 * passed by the caller.
 */
public final class PropertiesFeatureProvider implements FeatureProvider {

    /**
     * Name of the provider.
     */
    public static final String NAME = "properties";

    private static final String VARIANT_ON = "on";

    private static final String VARIANT_OFF = "off";

    private static final Logger logger = LoggerFactory.getLogger(PropertiesFeatureProvider.class);

    private static final Metadata METADATA = () -> NAME;

    private final Map<String, FlagDefinition> flags;

    private final Clock clock;

    PropertiesFeatureProvider(Map<String, FlagDefinition> flags, Clock clock) {
        Assert.notNull(flags, "flags cannot be null");
        Assert.notNull(clock, "clock cannot be null");
        this.flags = Map.copyOf(flags);
        this.clock = clock;
    }

    /**
     * Creates a provider that serves the given feature flags, by key. The clock tells the
     * time for the flags that are on during a period.
     */
    @Internal
    public static PropertiesFeatureProvider create(Map<String, FlagDefinition> flags, Clock clock) {
        return new PropertiesFeatureProvider(flags, clock);
    }

    /**
     * The feature flags the provider serves, by key.
     */
    @Internal
    public Map<String, FlagDefinition> getFlags() {
        return flags;
    }

    @Override
    public Metadata getMetadata() {
        return METADATA;
    }

    @Override
    public void initialize(EvaluationContext evaluationContext) {
        logger.info("Serving feature flags from configuration properties: {}", flags.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(entry -> describe(entry.getKey(), entry.getValue())).toList());
    }

    /**
     * A flag for the startup log: its key and what its conditions look at, so that an
     * ignored condition is easy to spot.
     */
    private static String describe(String key, FlagDefinition flag) {
        List<String> conditions = flag.conditions().stream().map(condition -> switch (condition) {
            case AttributeCondition attribute -> attribute.name();
            case ApplicationVersionCondition version -> EvaluationContextAttributes.APPLICATION_VERSION;
            case PeriodCondition period -> "period";
        }).toList();
        return conditions.isEmpty() ? key : "%s (when %s)".formatted(key, String.join(", ", conditions));
    }

    @Override
    public ProviderEvaluation<Boolean> getBooleanEvaluation(String key, Boolean defaultValue, EvaluationContext context) {
        return evaluate(key, defaultValue, context, Boolean.class, PropertiesFeatureProvider::toBoolean);
    }

    @Override
    public ProviderEvaluation<String> getStringEvaluation(String key, String defaultValue, EvaluationContext context) {
        return evaluate(key, defaultValue, context, String.class, Function.identity());
    }

    @Override
    public ProviderEvaluation<Integer> getIntegerEvaluation(String key, Integer defaultValue, EvaluationContext context) {
        return evaluate(key, defaultValue, context, Integer.class, value -> Integer.valueOf(value.strip()));
    }

    @Override
    public ProviderEvaluation<Long> getLongEvaluation(String key, Long defaultValue, EvaluationContext context) {
        return evaluate(key, defaultValue, context, Long.class, value -> Long.valueOf(value.strip()));
    }

    @Override
    public ProviderEvaluation<Double> getDoubleEvaluation(String key, Double defaultValue, EvaluationContext context) {
        return evaluate(key, defaultValue, context, Double.class, value -> Double.valueOf(value.strip()));
    }

    @Override
    public ProviderEvaluation<Value> getObjectEvaluation(String key, Value defaultValue, EvaluationContext context) {
        return evaluate(key, defaultValue, context, Value.class, Value::new);
    }

    private <T> ProviderEvaluation<T> evaluate(String key, T defaultValue, EvaluationContext context, Class<T> type, Function<String, T> converter) {
        FlagDefinition flag = flags.get(key);
        if (flag == null) {
            // No exception: in a chain, most evaluations of the flags of another provider end here.
            return ProviderEvaluation.<T>builder()
                    .value(defaultValue)
                    .errorCode(ErrorCode.FLAG_NOT_FOUND)
                    .errorMessage("Flag '%s' is not defined".formatted(key))
                    .reason(Reason.ERROR.name())
                    .build();
        }

        // The value when on is computed first, so that a flag of the wrong type is reported
        // whether it is on or off.
        T on = valueWhenOn(key, flag, type, converter);
        T off = flag instanceof BooleanFlag ? type.cast(type == Boolean.class ? Boolean.FALSE : new Value(false)) : defaultValue;

        // A value flag that is off returns the value of the caller, which is not one of its variants.
        String offVariant = flag instanceof BooleanFlag ? VARIANT_OFF : null;

        if (!flag.enabled()) {
            return evaluation(off, offVariant, Reason.DISABLED);
        }
        if (flag.conditions().isEmpty()) {
            return evaluation(on, VARIANT_ON, Reason.STATIC);
        }
        Instant now = clock.instant();
        boolean allHold = flag.conditions().stream().allMatch(condition -> condition.holds(context, now));
        return allHold ? evaluation(on, VARIANT_ON, Reason.TARGETING_MATCH) : evaluation(off, offVariant, Reason.DEFAULT);
    }

    private static <T> T valueWhenOn(String key, FlagDefinition flag, Class<T> type, Function<String, T> converter) {
        return switch (flag) {
            case BooleanFlag booleanFlag -> {
                if (type == Boolean.class) {
                    yield type.cast(Boolean.TRUE);
                }
                if (type == Value.class) {
                    yield type.cast(new Value(true));
                }
                throw new TypeMismatchError("Flag '%s' is a boolean flag".formatted(key));
            }
            case ValueFlag valueFlag -> {
                try {
                    yield converter.apply(valueFlag.value());
                } catch (IllegalArgumentException ex) {
                    throw new TypeMismatchError("The value of flag '%s' cannot be converted to %s".formatted(key, type.getSimpleName()));
                }
            }
        };
    }

    private static <T> ProviderEvaluation<T> evaluation(T value, @Nullable String variant, Reason reason) {
        return ProviderEvaluation.<T>builder().value(value).variant(variant).reason(reason.name()).build();
    }

    private static Boolean toBoolean(String value) {
        String text = value.strip();
        if ("true".equalsIgnoreCase(text)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(text)) {
            return Boolean.FALSE;
        }
        throw new IllegalArgumentException("'%s' is not a boolean".formatted(value));
    }

}
