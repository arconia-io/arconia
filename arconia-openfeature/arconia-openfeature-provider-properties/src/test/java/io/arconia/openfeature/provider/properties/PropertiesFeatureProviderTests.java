package io.arconia.openfeature.provider.properties;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import dev.openfeature.sdk.ErrorCode;
import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.ImmutableContext;
import dev.openfeature.sdk.ProviderEvaluation;
import dev.openfeature.sdk.Value;
import dev.openfeature.sdk.exceptions.TypeMismatchError;

import org.junit.jupiter.api.Test;

import io.arconia.openfeature.provider.properties.FlagCondition.ApplicationVersionCondition;
import io.arconia.openfeature.provider.properties.FlagCondition.AttributeCondition;
import io.arconia.openfeature.provider.properties.FlagCondition.PeriodCondition;
import io.arconia.openfeature.provider.properties.FlagDefinition.BooleanFlag;
import io.arconia.openfeature.provider.properties.FlagDefinition.ValueFlag;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link PropertiesFeatureProvider}.
 */
class PropertiesFeatureProviderTests {

    private static final Instant NOW = Instant.parse("2027-02-01T00:00:00Z");

    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private static final FlagCondition ACME = new AttributeCondition("tenantId", Set.of("acme", "zeppelin"));

    @Test
    void whenMetadataRequestedThenNameIsProperties() {
        assertThat(provider(Map.of()).getMetadata().getName()).isEqualTo("properties");
    }

    @Test
    void whenFlagUnknownThenDefaultValueWithFlagNotFound() {
        var evaluation = provider(Map.of()).getBooleanEvaluation("unknown", true, context(Map.of()));
        assertThat(evaluation.getValue()).isTrue();
        assertThat(evaluation.getErrorCode()).isEqualTo(ErrorCode.FLAG_NOT_FOUND);
        assertThat(evaluation.getErrorMessage()).isEqualTo("Flag 'unknown' is not defined");
        assertThat(evaluation.getReason()).isEqualTo("ERROR");
    }

    @Test
    void whenEnabledWithoutConditionsThenOnWithStaticReason() {
        var evaluation = evaluate(provider(Map.of("flag", new BooleanFlag(true, List.of()))), "flag", context(Map.of()));
        assertEvaluation(evaluation, true, "on", "STATIC");
    }

    @Test
    void whenDisabledThenOffWhateverTheConditions() {
        var evaluation = evaluate(provider(Map.of("flag", new BooleanFlag(false, List.of(ACME)))), "flag", context(Map.of("tenantId", "acme")));
        assertEvaluation(evaluation, false, "off", "DISABLED");
    }

    @Test
    void whenAllConditionsHoldThenOnWithTargetingMatchReason() {
        var flag = new BooleanFlag(true, List.of(ACME, new AttributeCondition("region", Set.of("dk"))));
        var evaluation = evaluate(provider(Map.of("flag", flag)), "flag", context(Map.of("tenantId", "acme", "region", "dk")));
        assertEvaluation(evaluation, true, "on", "TARGETING_MATCH");
    }

    @Test
    void whenOneConditionFailsThenOffWithDefaultReason() {
        var flag = new BooleanFlag(true, List.of(ACME, new AttributeCondition("region", Set.of("dk"))));
        var evaluation = evaluate(provider(Map.of("flag", flag)), "flag", context(Map.of("tenantId", "acme", "region", "se")));
        assertEvaluation(evaluation, false, "off", "DEFAULT");
    }

    @Test
    void whenAttributeMissingThenConditionFails() {
        assertThat(ACME.holds(context(Map.of()), NOW)).isFalse();
        assertThat(ACME.holds(new ImmutableContext(Map.of("tenantId", new Value(new ImmutableContext(Map.of())))), NOW)).isFalse();
    }

    @Test
    void whenAttributeIsListThenOneMatchingElementIsEnough() {
        var context = new ImmutableContext(Map.of("tenantId", new Value(List.of(new Value("other"), new Value("zeppelin")))));
        assertThat(ACME.holds(context, NOW)).isTrue();
        assertThat(ACME.holds(new ImmutableContext(Map.of("tenantId", new Value(List.of(new Value("other"))))), NOW)).isFalse();
    }

    @Test
    void whenAttributeIsNumberOrBooleanThenComparedAsText() {
        assertThat(new AttributeCondition("level", Set.of("3")).holds(context(Map.of("level", 3)), NOW)).isTrue();
        assertThat(new AttributeCondition("beta", Set.of("true")).holds(context(Map.of("beta", true)), NOW)).isTrue();
    }

    @Test
    void whenAttributeIsDecimalWithWholeValueThenItMatchesTheWholeNumber() {
        var condition = new AttributeCondition("level", Set.of("3", "2.5"));
        assertThat(condition.holds(context(Map.of("level", 3.0)), NOW)).isTrue();
        assertThat(condition.holds(context(Map.of("level", 2.5)), NOW)).isTrue();
        assertThat(condition.holds(context(Map.of("level", 3.5)), NOW)).isFalse();
    }

    @Test
    void whenConfiguredValueIsDecimalWithWholeValueThenItMatchesTheWholeNumber() {
        var condition = new AttributeCondition("level", Set.of("3.0"));
        assertThat(condition.values()).containsExactly("3");
        assertThat(condition.holds(context(Map.of("level", 3)), NOW)).isTrue();
        assertThat(condition.holds(context(Map.of("level", 3.0)), NOW)).isTrue();
        assertThat(condition.holds(context(Map.of("level", "3.0")), NOW)).isTrue();
        assertThat(condition.holds(context(Map.of("level", "3.5")), NOW)).isFalse();
    }

    @Test
    void whenApplicationVersionWithinRangeThenConditionHolds() {
        var condition = new ApplicationVersionCondition(Version.parse("2.4.0"), Version.parse("3.0.0"));
        assertThat(condition.holds(version("2.4.0"), NOW)).isTrue();
        assertThat(condition.holds(version("2.4.0-SNAPSHOT"), NOW)).isTrue();
        assertThat(condition.holds(version("2.9.9"), NOW)).isTrue();
        assertThat(condition.holds(version("2.3.9"), NOW)).isFalse();
        assertThat(condition.holds(version("3.0.0"), NOW)).isFalse();
    }

    @Test
    void whenApplicationVersionRangeOpenEndedThenOnlyOneBoundApplies() {
        assertThat(new ApplicationVersionCondition(Version.parse("2.4.0"), null).holds(version("9.0.0"), NOW)).isTrue();
        assertThat(new ApplicationVersionCondition(null, Version.parse("3.0.0")).holds(version("0.1"), NOW)).isTrue();
        assertThat(new ApplicationVersionCondition(null, Version.parse("3.0.0")).holds(version("3.0"), NOW)).isFalse();
    }

    @Test
    void whenApplicationVersionUnknownOrNotMadeOfNumbersThenConditionFails() {
        var condition = new ApplicationVersionCondition(Version.parse("1.0.0"), null);
        assertThat(condition.holds(context(Map.of()), NOW)).isFalse();
        assertThat(condition.holds(version("latest"), NOW)).isFalse();
        assertThat(condition.holds(context(Map.of("applicationVersion", 2)), NOW)).isFalse();
    }

    @Test
    void whenNowWithinPeriodThenConditionHolds() {
        assertThat(new PeriodCondition(NOW, NOW.plusSeconds(1)).holds(context(Map.of()), NOW)).isTrue();
        assertThat(new PeriodCondition(NOW.minusSeconds(60), null).holds(context(Map.of()), NOW)).isTrue();
        assertThat(new PeriodCondition(null, NOW.plusSeconds(60)).holds(context(Map.of()), NOW)).isTrue();
    }

    @Test
    void whenNowOutsidePeriodThenConditionFails() {
        assertThat(new PeriodCondition(NOW.plusSeconds(1), null).holds(context(Map.of()), NOW)).isFalse();
        assertThat(new PeriodCondition(NOW.minusSeconds(60), NOW).holds(context(Map.of()), NOW)).isFalse();
    }

    @Test
    void whenPeriodConditionDefinedThenTheClockOfTheProviderIsUsed() {
        var flag = new BooleanFlag(true, List.of(new PeriodCondition(NOW, NOW.plusSeconds(60))));
        assertEvaluation(evaluate(provider(Map.of("flag", flag)), "flag", context(Map.of())), true, "on", "TARGETING_MATCH");
    }

    @Test
    void whenConditionBoundsInvalidThenThrow() {
        assertThatThrownBy(() -> new ApplicationVersionCondition(null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ApplicationVersionCondition(Version.parse("2.0"), Version.parse("2.0.0")))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("from must be lower than until");
        assertThatThrownBy(() -> new PeriodCondition(null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PeriodCondition(NOW, NOW)).isInstanceOf(IllegalArgumentException.class).hasMessage("from must be before until");
        assertThatThrownBy(() -> new AttributeCondition("region", Set.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void whenValueFlagOnThenValueIsConvertedToTheRequestedType() {
        var provider = provider(Map.of("text", new ValueFlag(true, "Hello", List.of()), "number", new ValueFlag(true, " 42 ", List.of()),
                "switch", new ValueFlag(true, "TRUE", List.of())));
        var context = context(Map.of());
        assertEvaluation(provider.getStringEvaluation("text", "default", context), "Hello", "on", "STATIC");
        assertEvaluation(provider.getIntegerEvaluation("number", 0, context), 42, "on", "STATIC");
        assertEvaluation(provider.getDoubleEvaluation("number", 0.0, context), 42.0, "on", "STATIC");
        assertEvaluation(provider.getBooleanEvaluation("switch", false, context), true, "on", "STATIC");
        assertThat(provider.getObjectEvaluation("text", new Value(), context).getValue().asString()).isEqualTo("Hello");
    }

    @Test
    void whenLongValueBeyondTheRangeOfDoubleThenItIsReturnedExactly() {
        var provider = provider(Map.of("big", new ValueFlag(true, "9007199254740993", List.of())));
        assertEvaluation(provider.getLongEvaluation("big", 0L, context(Map.of())), 9007199254740993L, "on", "STATIC");
    }

    @Test
    void whenValueFlagOffThenDefaultValueIsReturnedWithoutVariant() {
        var provider = provider(Map.of("text", new ValueFlag(true, "Hello", List.of(ACME)), "disabled", new ValueFlag(false, "Hello", List.of())));
        assertEvaluation(provider.getStringEvaluation("text", "default", context(Map.of("tenantId", "other"))), "default", null, "DEFAULT");
        assertEvaluation(provider.getStringEvaluation("disabled", "default", context(Map.of())), "default", null, "DISABLED");
    }

    @Test
    void whenValueCannotBeConvertedThenThrowTypeMismatchAlsoWhenOff() {
        var provider = provider(Map.of("text", new ValueFlag(false, "Hello", List.of())));
        assertThatThrownBy(() -> provider.getIntegerEvaluation("text", 0, context(Map.of())))
                .isInstanceOf(TypeMismatchError.class)
                .hasMessage("The value of flag 'text' cannot be converted to Integer");
        assertThatThrownBy(() -> provider.getBooleanEvaluation("text", false, context(Map.of()))).isInstanceOf(TypeMismatchError.class);
    }

    @Test
    void whenBooleanFlagEvaluatedAsAnotherTypeThenThrowTypeMismatch() {
        var provider = provider(Map.of("flag", new BooleanFlag(true, List.of())));
        assertThatThrownBy(() -> provider.getStringEvaluation("flag", "default", context(Map.of())))
                .isInstanceOf(TypeMismatchError.class)
                .hasMessage("Flag 'flag' is a boolean flag");
        assertThat(provider.getObjectEvaluation("flag", new Value(), context(Map.of())).getValue().asBoolean()).isTrue();
    }

    private static PropertiesFeatureProvider provider(Map<String, FlagDefinition> flags) {
        return new PropertiesFeatureProvider(flags, CLOCK);
    }

    private static ProviderEvaluation<Boolean> evaluate(PropertiesFeatureProvider provider, String key, EvaluationContext context) {
        return provider.getBooleanEvaluation(key, false, context);
    }

    private static EvaluationContext version(String version) {
        return context(Map.of("applicationVersion", version));
    }

    private static EvaluationContext context(Map<String, Object> attributes) {
        Map<String, Value> values = new LinkedHashMap<>();
        attributes.forEach((name, value) -> values.put(name, Value.objectToValue(value)));
        return new ImmutableContext(values);
    }

    private static <T> void assertEvaluation(ProviderEvaluation<T> evaluation, T value, String variant, String reason) {
        assertThat(evaluation.getValue()).isEqualTo(value);
        assertThat(evaluation.getVariant()).isEqualTo(variant);
        assertThat(evaluation.getReason()).isEqualTo(reason);
    }

}
