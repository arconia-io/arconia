package io.arconia.openfeature.provider.properties;

import java.util.List;

import org.springframework.util.Assert;

import io.arconia.core.annotations.Internal;

/**
 * A feature flag defined in the configuration of the application. A flag is on when it is
 * enabled and all its conditions hold.
 */
@Internal
public sealed interface FlagDefinition {

    /**
     * Whether the flag is enabled. A flag that is not enabled is off, whatever its conditions.
     */
    boolean enabled();

    /**
     * Conditions that must all hold for the flag to be on.
     */
    List<FlagCondition> conditions();

    /**
     * A flag that is true when on and false when off.
     */
    record BooleanFlag(boolean enabled, List<FlagCondition> conditions) implements FlagDefinition {

        public BooleanFlag {
            Assert.notNull(conditions, "conditions cannot be null");
            conditions = List.copyOf(conditions);
        }

    }

    /**
     * A flag that has a value when on. When off, an evaluation gets the default value
     * passed by the caller.
     */
    record ValueFlag(boolean enabled, String value, List<FlagCondition> conditions) implements FlagDefinition {

        public ValueFlag {
            Assert.notNull(value, "value cannot be null");
            Assert.notNull(conditions, "conditions cannot be null");
            conditions = List.copyOf(conditions);
        }

    }

}
