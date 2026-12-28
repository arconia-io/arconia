package io.arconia.openfeature.provider.properties;

import java.time.Instant;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.Value;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.util.Assert;

import io.arconia.core.annotations.Internal;
import io.arconia.openfeature.context.EvaluationContextAttributes;

/**
 * A condition that must hold for a flag to be on.
 */
@Internal
public sealed interface FlagCondition {

    /**
     * Whether the condition holds for the given evaluation context at the given time.
     */
    boolean holds(EvaluationContext context, Instant now);

    /**
     * Holds when an attribute of the evaluation context has one of the given values. Values
     * are compared as text, and a decimal number with a whole value is written without its
     * decimal part on both sides, so that {@code 3.0} matches {@code 3}. For an attribute holding a list,
     * one matching element is enough. An attribute that is missing or holds a structure
     * never matches.
     */
    record AttributeCondition(String name, Set<String> values) implements FlagCondition {

        /**
         * Above it, a double can't hold every whole number exactly.
         */
        private static final double MAX_EXACT_WHOLE_NUMBER = 0x1p53;

        private static final Pattern WHOLE_DECIMAL = Pattern.compile("-?\\d+\\.0+");

        public AttributeCondition {
            Assert.hasText(name, "name cannot be null or empty");
            Assert.notEmpty(values, "values cannot be null or empty");
            values = values.stream().map(AttributeCondition::text).collect(Collectors.toUnmodifiableSet());
        }

        @Override
        public boolean holds(EvaluationContext context, Instant now) {
            Value value = context.getValue(name);
            if (value == null || value.isNull() || value.isStructure()) {
                return false;
            }
            if (value.isList()) {
                return value.asList().stream().anyMatch(this::matches);
            }
            return matches(value);
        }

        private boolean matches(Value value) {
            if (value.isNull() || value.isStructure() || value.isList()) {
                return false;
            }
            return values.contains(text(value.asObject()));
        }

        private static String text(@Nullable Object value) {
            if (value instanceof Double number && number == Math.rint(number) && Math.abs(number) < MAX_EXACT_WHOLE_NUMBER) {
                return String.valueOf(number.longValue());
            }
            String text = String.valueOf(value);
            return WHOLE_DECIMAL.matcher(text).matches() ? text.substring(0, text.indexOf('.')) : text;
        }

    }

    /**
     * Holds when the version of the application, as found in the evaluation context, is at
     * least {@code from} and lower than {@code until}. Either bound can be left open.
     * A missing version, or one that is not made of numbers, never matches.
     */
    record ApplicationVersionCondition(@Nullable Version from, @Nullable Version until) implements FlagCondition {

        private static final Logger logger = LoggerFactory.getLogger(ApplicationVersionCondition.class);

        public ApplicationVersionCondition {
            Assert.isTrue(from != null || until != null, "from and until cannot both be null");
            Assert.isTrue(from == null || until == null || from.compareTo(until) < 0, "from must be lower than until");
        }

        @Override
        public boolean holds(EvaluationContext context, Instant now) {
            Value value = context.getValue(EvaluationContextAttributes.APPLICATION_VERSION);
            if (value == null || !value.isString()) {
                return false;
            }
            Version version;
            try {
                version = Version.parse(value.asString());
            } catch (IllegalArgumentException ex) {
                logger.debug("The application version '{}' cannot be compared, so the condition doesn't hold", value.asString());
                return false;
            }
            return (from == null || version.compareTo(from) >= 0) && (until == null || version.compareTo(until) < 0);
        }

    }

    /**
     * Holds from {@code from}, included, until {@code until}, excluded. Either bound can
     * be left open.
     */
    record PeriodCondition(@Nullable Instant from, @Nullable Instant until) implements FlagCondition {

        public PeriodCondition {
            Assert.isTrue(from != null || until != null, "from and until cannot both be null");
            Assert.isTrue(from == null || until == null || from.isBefore(until), "from must be before until");
        }

        @Override
        public boolean holds(EvaluationContext context, Instant now) {
            return (from == null || !now.isBefore(from)) && (until == null || now.isBefore(until));
        }

    }

}
