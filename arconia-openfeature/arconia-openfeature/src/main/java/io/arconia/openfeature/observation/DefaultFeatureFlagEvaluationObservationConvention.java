package io.arconia.openfeature.observation;

import java.util.Locale;

import dev.openfeature.sdk.FlagEvaluationDetails;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;

import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Incubating;
import io.arconia.openfeature.observation.FeatureFlagEvaluationObservationDocumentation.HighCardinalityKeyNames;
import io.arconia.openfeature.observation.FeatureFlagEvaluationObservationDocumentation.LowCardinalityKeyNames;

/**
 * Default {@link FeatureFlagEvaluationObservationConvention}, following the OpenTelemetry
 * Semantic Conventions for feature flags.
 * <p>
 * The identifier of the evaluation context is only included on request, since it is often
 * the targeting key, which can identify a user.
 */
@Incubating
public class DefaultFeatureFlagEvaluationObservationConvention implements FeatureFlagEvaluationObservationConvention {

    private static final String NAME = "feature_flag.evaluation";

    private static final String UNKNOWN = "unknown";

    private static final String METADATA_CONTEXT_ID = "contextId";

    private static final String METADATA_FLAG_SET_ID = "flagSetId";

    private static final String METADATA_VERSION = "version";

    private final boolean includeContextId;

    public DefaultFeatureFlagEvaluationObservationConvention() {
        this(false);
    }

    public DefaultFeatureFlagEvaluationObservationConvention(boolean includeContextId) {
        this.includeContextId = includeContextId;
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String getContextualName(FeatureFlagEvaluationObservationContext context) {
        return NAME + " " + context.getFlagKey();
    }

    @Override
    public KeyValues getLowCardinalityKeyValues(FeatureFlagEvaluationObservationContext context) {
        FlagEvaluationDetails<?> details = context.getDetails();
        String providerName = context.getProviderName();
        String reason = details != null ? details.getReason() : null;
        return KeyValues.of(
                KeyValue.of(LowCardinalityKeyNames.FLAG_KEY, context.getFlagKey()),
                KeyValue.of(LowCardinalityKeyNames.PROVIDER_NAME, StringUtils.hasText(providerName) ? providerName : UNKNOWN),
                KeyValue.of(LowCardinalityKeyNames.RESULT_REASON, StringUtils.hasText(reason) ? reason.toLowerCase(Locale.ROOT) : UNKNOWN),
                KeyValue.of(LowCardinalityKeyNames.ERROR_TYPE, details != null && details.getErrorCode() != null
                        ? details.getErrorCode().name().toLowerCase(Locale.ROOT) : KeyValue.NONE_VALUE));
    }

    @Override
    public KeyValues getHighCardinalityKeyValues(FeatureFlagEvaluationObservationContext context) {
        FlagEvaluationDetails<?> details = context.getDetails();
        if (details == null) {
            return KeyValues.empty();
        }
        KeyValues keyValues = KeyValues.empty();

        // The value is only recorded when the provider has no variant to describe it, and only
        // for boolean and number flags: text and objects can be large or hold private data.
        if (StringUtils.hasText(details.getVariant())) {
            keyValues = keyValues.and(KeyValue.of(HighCardinalityKeyNames.RESULT_VARIANT, details.getVariant()));
        } else if (details.getValue() instanceof Boolean || details.getValue() instanceof Number) {
            keyValues = keyValues.and(KeyValue.of(HighCardinalityKeyNames.RESULT_VALUE, String.valueOf(details.getValue())));
        }

        if (details.getErrorCode() != null && StringUtils.hasText(details.getErrorMessage())) {
            keyValues = keyValues.and(KeyValue.of(HighCardinalityKeyNames.ERROR_MESSAGE, details.getErrorMessage()));
        }

        if (includeContextId) {
            String contextId = metadata(details, METADATA_CONTEXT_ID);
            if (contextId == null && StringUtils.hasText(context.getTargetingKey())) {
                contextId = context.getTargetingKey();
            }
            if (contextId != null) {
                keyValues = keyValues.and(KeyValue.of(HighCardinalityKeyNames.CONTEXT_ID, contextId));
            }
        }

        String flagSetId = metadata(details, METADATA_FLAG_SET_ID);
        if (flagSetId != null) {
            keyValues = keyValues.and(KeyValue.of(HighCardinalityKeyNames.SET_ID, flagSetId));
        }
        String version = metadata(details, METADATA_VERSION);
        if (version != null) {
            keyValues = keyValues.and(KeyValue.of(HighCardinalityKeyNames.VERSION, version));
        }
        return keyValues;
    }

    /**
     * The value a provider gave for the flag under the given metadata key, as text.
     */
    @Nullable
    private static String metadata(FlagEvaluationDetails<?> details, String key) {
        if (details.getFlagMetadata() == null) {
            return null;
        }
        Object value = details.getFlagMetadata().asUnmodifiableMap().get(key);
        return value != null && StringUtils.hasText(value.toString()) ? value.toString() : null;
    }

}
