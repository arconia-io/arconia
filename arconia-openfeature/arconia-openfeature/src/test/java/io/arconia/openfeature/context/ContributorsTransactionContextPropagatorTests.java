package io.arconia.openfeature.context;

import java.util.List;
import java.util.Map;

import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.ImmutableContext;
import dev.openfeature.sdk.Value;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link ContributorsTransactionContextPropagator}.
 */
class ContributorsTransactionContextPropagatorTests {

    @Test
    void whenNoContributorsAndNoExplicitContextThenNoContext() {
        var propagator = new ContributorsTransactionContextPropagator(List.of());
        assertThat(propagator.getTransactionContext()).isNull();
    }

    @Test
    void whenContributorsDefinedThenTheyRunInOrderAtEachCall() {
        var tenants = new String[] { "acme" };
        var propagator = new ContributorsTransactionContextPropagator(List.of(
                context -> context.add("tenantId", tenants[0]).add("region", "dk"),
                context -> context.add("region", "se").setTargetingKey("user-1")));

        EvaluationContext context = propagator.getTransactionContext();
        assertThat(context).isNotNull();
        assertThat(context.getTargetingKey()).isEqualTo("user-1");
        assertThat(context.getValue("tenantId").asString()).isEqualTo("acme");
        assertThat(context.getValue("region").asString()).isEqualTo("se");

        tenants[0] = "zeppelin";
        EvaluationContext next = propagator.getTransactionContext();
        assertThat(next).isNotNull();
        assertThat(next.getValue("tenantId").asString()).isEqualTo("zeppelin");
    }

    @Test
    void whenContributorFailsThenItIsSkippedAndTheOthersStillContribute() {
        var propagator = new ContributorsTransactionContextPropagator(List.of(
                context -> context.add("tenantId", "acme"),
                context -> {
                    throw new IllegalStateException("No request bound to the current thread");
                },
                context -> context.add("region", "se")));

        for (int i = 0; i < 2; i++) {
            EvaluationContext context = propagator.getTransactionContext();
            assertThat(context).isNotNull();
            assertThat(context.getValue("tenantId").asString()).isEqualTo("acme");
            assertThat(context.getValue("region").asString()).isEqualTo("se");
        }
    }

    @Test
    void whenContextSetExplicitlyThenItWinsOverContributedData() {
        var propagator = new ContributorsTransactionContextPropagator(List.of(
                context -> context.add("tenantId", "acme").add("region", "dk")));
        propagator.setTransactionContext(new ImmutableContext("user-2", Map.of("region", new Value("se"))));

        EvaluationContext context = propagator.getTransactionContext();
        assertThat(context).isNotNull();
        assertThat(context.getTargetingKey()).isEqualTo("user-2");
        assertThat(context.getValue("tenantId").asString()).isEqualTo("acme");
        assertThat(context.getValue("region").asString()).isEqualTo("se");
    }

}
