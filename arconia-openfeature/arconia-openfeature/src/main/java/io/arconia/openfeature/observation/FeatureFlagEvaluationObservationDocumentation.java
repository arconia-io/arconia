package io.arconia.openfeature.observation;

import io.micrometer.common.docs.KeyName;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationConvention;
import io.micrometer.observation.docs.ObservationDocumentation;

import io.arconia.core.annotations.Incubating;

/**
 * Documented observation of the evaluation of a feature flag.
 * <p>
 * The names follow the OpenTelemetry Semantic Conventions for feature flags, which are a
 * release candidate, not yet stable, so they can change when the conventions do.
 */
@Incubating
public enum FeatureFlagEvaluationObservationDocumentation implements ObservationDocumentation {

    /**
     * Evaluation of a feature flag.
     */
    EVALUATION {
        @Override
        public Class<? extends ObservationConvention<? extends Observation.Context>> getDefaultConvention() {
            return DefaultFeatureFlagEvaluationObservationConvention.class;
        }

        @Override
        public KeyName[] getLowCardinalityKeyNames() {
            return LowCardinalityKeyNames.values();
        }

        @Override
        public KeyName[] getHighCardinalityKeyNames() {
            return HighCardinalityKeyNames.values();
        }
    };

    public enum LowCardinalityKeyNames implements KeyName {

        /**
         * Key of the flag.
         */
        FLAG_KEY {
            @Override
            public String asString() {
                return "feature_flag.key";
            }
        },

        /**
         * Name of the provider that evaluated the flag.
         */
        PROVIDER_NAME {
            @Override
            public String asString() {
                return "feature_flag.provider.name";
            }
        },

        /**
         * Reason why the flag has its value.
         */
        RESULT_REASON {
            @Override
            public String asString() {
                return "feature_flag.result.reason";
            }
        },

        /**
         * Kind of error the evaluation ended with, if any.
         */
        ERROR_TYPE {
            @Override
            public String asString() {
                return "error.type";
            }
        }

    }

    public enum HighCardinalityKeyNames implements KeyName {

        /**
         * Variant the flag evaluated to, when the provider has variants.
         */
        RESULT_VARIANT {
            @Override
            public String asString() {
                return "feature_flag.result.variant";
            }
        },

        /**
         * Value the flag evaluated to, when the provider has no variant for it. Only recorded
         * for boolean and number flags, since text and objects can be large or hold private
         * data.
         */
        RESULT_VALUE {
            @Override
            public String asString() {
                return "feature_flag.result.value";
            }
        },

        /**
         * Identifier of the evaluation context, such as the targeting key.
         */
        CONTEXT_ID {
            @Override
            public String asString() {
                return "feature_flag.context.id";
            }
        },

        /**
         * Details about the error the evaluation ended with, if any.
         */
        ERROR_MESSAGE {
            @Override
            public String asString() {
                return "feature_flag.error.message";
            }
        },

        /**
         * Identifier of the set of flags the flag belongs to.
         */
        SET_ID {
            @Override
            public String asString() {
                return "feature_flag.set.id";
            }
        },

        /**
         * Version of the rules used for the evaluation.
         */
        VERSION {
            @Override
            public String asString() {
                return "feature_flag.version";
            }
        }

    }

}
