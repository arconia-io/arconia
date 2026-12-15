package io.arconia.openfeature.provider.unleash;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import dev.openfeature.sdk.ImmutableContext;
import dev.openfeature.sdk.Value;

import io.getunleash.engine.Context;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link UnleashContextMapper}.
 */
class UnleashContextMapperTests {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-13T10:15:00Z"), ZoneOffset.UTC);

    private final UnleashContextMapper mapper = new UnleashContextMapper("library", "production", CLOCK);

    @Test
    void whenContextEmptyThenApplicationSettingsAndCurrentTimeAreSet() {
        Context context = mapper.map(ImmutableContext.EMPTY);
        assertThat(context.getAppName()).isEqualTo("library");
        assertThat(context.getEnvironment()).isEqualTo("production");
        assertThat(context.getUserId()).isNull();
        assertThat(context.getProperties()).isEmpty();
    }

    @Test
    void whenTimeOnAWholeMinuteThenCurrentTimeStillHasItsSeconds() {
        assertThat(mapper.map(ImmutableContext.EMPTY).getCurrentTime()).isEqualTo("2026-12-13T10:15:00Z");
    }

    @Test
    void whenTargetingKeySetThenItIsTheUserId() {
        Context context = mapper.map(new ImmutableContext("user-1"));
        assertThat(context.getUserId()).isEqualTo("user-1");
        assertThat(context.getProperties()).isEmpty();
    }

    @Test
    void whenAttributeNamedAfterAnUnleashFieldThenItIsThatField() {
        Context context = mapper.map(new ImmutableContext(Map.of(
                "appName", new Value("bookshop"),
                "environment", new Value("staging"),
                "sessionId", new Value("session-1"),
                "remoteAddress", new Value("10.0.0.1"),
                "currentTime", new Value("2027-01-01T00:00:00Z"))));
        assertThat(context.getAppName()).isEqualTo("bookshop");
        assertThat(context.getEnvironment()).isEqualTo("staging");
        assertThat(context.getSessionId()).isEqualTo("session-1");
        assertThat(context.getRemoteAddress()).isEqualTo("10.0.0.1");
        assertThat(context.getCurrentTime()).isEqualTo("2027-01-01T00:00:00Z");
        assertThat(context.getProperties()).isEmpty();
    }

    @Test
    void whenOtherAttributesThenSimpleValuesArePropertiesAsText() {
        Context context = mapper.map(new ImmutableContext(Map.of(
                "tenantId", new Value("acme"),
                "level", new Value(3),
                "premium", new Value(true),
                "roles", new Value(List.of(new Value("admin"))),
                "address", new Value(new ImmutableContext(Map.of("city", new Value("Aarhus")))))));
        assertThat(context.getProperties()).containsOnly(Map.entry("tenantId", "acme"), Map.entry("level", "3"), Map.entry("premium", "true"));
    }

}
