package io.arconia.openfeature.provider.properties.autoconfigure;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.util.StringUtils;

import io.arconia.openfeature.context.EvaluationContextAttributes;
import io.arconia.openfeature.provider.properties.FlagCondition;
import io.arconia.openfeature.provider.properties.FlagCondition.ApplicationVersionCondition;
import io.arconia.openfeature.provider.properties.FlagCondition.AttributeCondition;
import io.arconia.openfeature.provider.properties.FlagCondition.PeriodCondition;
import io.arconia.openfeature.provider.properties.FlagDefinition;
import io.arconia.openfeature.provider.properties.FlagDefinition.BooleanFlag;
import io.arconia.openfeature.provider.properties.FlagDefinition.ValueFlag;
import io.arconia.openfeature.provider.properties.Version;

/**
 * Turns the flags of the configuration properties into flag definitions. A flag that is
 * defined incorrectly fails the startup of the application, naming the property to fix.
 */
final class FlagDefinitions {

    private FlagDefinitions() {}

    static Map<String, FlagDefinition> from(FeatureFlagsProperties properties) {
        Map<String, FlagDefinition> definitions = new LinkedHashMap<>();
        properties.getFlags().forEach((key, flag) -> definitions.put(key, definition(key, flag)));
        return definitions;
    }

    private static FlagDefinition definition(String key, FeatureFlagsProperties.Flag flag) {
        String prefix = "%s.flags.%s.when".formatted(FeatureFlagsProperties.CONFIG_PREFIX, bracketed(key));
        FeatureFlagsProperties.When when = flag.getWhen();
        List<FlagCondition> conditions = new ArrayList<>();

        if (when.getTenantId() != null) {
            conditions.add(new AttributeCondition(EvaluationContextAttributes.TENANT_ID, values(prefix + ".tenant-id", when.getTenantId())));
        }

        FeatureFlagsProperties.VersionRange versions = when.getApplicationVersion();
        Version fromVersion = version(prefix + ".application-version.from", versions.getFrom());
        Version untilVersion = version(prefix + ".application-version.until", versions.getUntil());
        if (fromVersion != null && untilVersion != null && fromVersion.compareTo(untilVersion) >= 0) {
            throw new InvalidConfigurationPropertyValueException(prefix + ".application-version.until", versions.getUntil(),
                    "It must be a version higher than the one of 'from' (%s).".formatted(versions.getFrom()));
        }
        if (fromVersion != null || untilVersion != null) {
            conditions.add(new ApplicationVersionCondition(fromVersion, untilVersion));
        }

        FeatureFlagsProperties.Period period = when.getPeriod();
        Instant from = moment(prefix + ".period.from", period.getFrom());
        Instant until = moment(prefix + ".period.until", period.getUntil());
        if (from != null && until != null && !from.isBefore(until)) {
            throw new InvalidConfigurationPropertyValueException(prefix + ".period.until", period.getUntil(),
                    "It must be later than 'from' (%s).".formatted(period.getFrom()));
        }
        if (from != null || until != null) {
            conditions.add(new PeriodCondition(from, until));
        }

        Map<String, List<String>> attributes = when.getAttributes();
        if (attributes != null) {
            if (attributes.isEmpty()) {
                throw emptyCondition(prefix + ".attributes", attributes);
            }
            attributes.forEach((name, values) -> conditions.add(new AttributeCondition(name, values(prefix + ".attributes." + bracketed(name), values))));
        }

        String value = flag.getValue();
        return value != null ? new ValueFlag(flag.isEnabled(), value, conditions) : new BooleanFlag(flag.isEnabled(), conditions);
    }

    /**
     * A flag key or attribute name as it is written in a property: in brackets when it
     * contains dots.
     */
    private static String bracketed(String name) {
        return name.contains(".") ? "[" + name + "]" : name;
    }

    /**
     * The values a condition accepts. A condition that is set must accept at least one value:
     * an empty one, such as a placeholder whose variable is not set, would otherwise drop the
     * condition and turn the flag on for everyone.
     */
    private static Set<String> values(String property, List<String> values) {
        Set<String> accepted = values.stream().filter(StringUtils::hasText).map(String::strip).collect(Collectors.toUnmodifiableSet());
        if (accepted.isEmpty()) {
            throw emptyCondition(property, values);
        }
        return accepted;
    }

    @Nullable
    private static Version version(String property, @Nullable String text) {
        if (text == null) {
            return null;
        }
        if (!StringUtils.hasText(text)) {
            throw emptyCondition(property, text);
        }
        try {
            return Version.parse(text);
        } catch (IllegalArgumentException ex) {
            throw new InvalidConfigurationPropertyValueException(property, text, "It must be a version made of numbers separated by dots, such as 2.4.0.");
        }
    }

    @Nullable
    private static Instant moment(String property, @Nullable String text) {
        if (text == null) {
            return null;
        }
        if (!StringUtils.hasText(text)) {
            throw emptyCondition(property, text);
        }
        try {
            return Instant.parse(text.strip());
        } catch (DateTimeParseException ex) {
            throw new InvalidConfigurationPropertyValueException(property, text,
                    "It must be a moment in the ISO-8601 format with a time zone offset, such as 2027-01-01T00:00:00+01:00.");
        }
    }

    private static InvalidConfigurationPropertyValueException emptyCondition(String property, Object value) {
        return new InvalidConfigurationPropertyValueException(property, value,
                "It must not be empty. To put no condition on the flag, remove the property.");
    }

}
