package io.arconia.dev.services.core.registration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.arconia.dev.services.api.config.DevServicesProperties;
import io.arconia.dev.services.api.config.ReuseStrategy;
import io.arconia.dev.services.core.TestDevServicesProperties;
import io.arconia.dev.services.core.registration.DevServicesTestSupport.TestPostgresContainer;

import static io.arconia.dev.services.core.registration.DevServicesTestSupport.enableDevMode;
import static io.arconia.dev.services.core.registration.DevServicesTestSupport.resetBootstrapMode;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link ReuseDecision}.
 */
class ReuseDecisionTests {

    @BeforeEach
    @AfterEach
    void reset() {
        resetBootstrapMode();
    }

    @Test
    void whenNoneStrategyThenNoReuseStrategyApplies() {
        enableDevMode();

        var decision = ReuseDecision.decide(serviceSpec(TestDevServicesProperties.DEFAULT), () -> true, false);

        assertThat(decision.effective()).isEqualTo(ReuseStrategy.NONE);
        assertThat(decision.reason()).isNull();
    }

    @Test
    void whenReuseStrategyCanBeAppliedThenItIsInEffect() {
        enableDevMode();

        var decision = ReuseDecision.decide(serviceSpec(TestDevServicesProperties.FRAMEWORK), () -> false, false);

        assertThat(decision.effective()).isEqualTo(ReuseStrategy.FRAMEWORK);
        assertThat(decision.reason()).isNull();
    }

    @Test
    void whenNotInDevModeThenNoReuseStrategyApplies() {
        var decision = ReuseDecision.decide(serviceSpec(TestDevServicesProperties.FRAMEWORK), () -> true, false);

        assertThat(decision.effective()).isEqualTo(ReuseStrategy.NONE);
        assertThat(decision.reason()).isNull();
    }

    @Test
    void whenNotInDevModeAndNoneConfiguredThenNothingToReport() {
        var decision = ReuseDecision.decide(serviceSpec(TestDevServicesProperties.DEFAULT), () -> true, false);

        assertThat(decision.effective()).isEqualTo(ReuseStrategy.NONE);
        assertThat(decision.reason()).isNull();
    }

    @Test
    void whenTestcontainersReuseIsNotEnabledThenReuseStrategyIsNotApplied() {
        enableDevMode();

        var decision = ReuseDecision.decide(serviceSpec(TestDevServicesProperties.TESTCONTAINERS), () -> false, false);

        assertThat(decision.effective()).isEqualTo(ReuseStrategy.NONE);
        assertThat(decision.reason()).contains("testcontainers.reuse.enable").contains("TESTCONTAINERS_REUSE_ENABLE");
    }

    @Test
    void whenTestcontainersReuseIsEnabledThenReuseStrategyIsInEffect() {
        enableDevMode();

        var decision = ReuseDecision.decide(serviceSpec(TestDevServicesProperties.TESTCONTAINERS), () -> true, false);

        assertThat(decision.effective()).isEqualTo(ReuseStrategy.TESTCONTAINERS);
        assertThat(decision.reason()).isNull();
    }

    @Test
    void whenTestcontainersStrategyWithSharedNetworkThenReuseStrategyIsNotApplied() {
        enableDevMode();

        // A reusable container on the shared network would never be found again by Testcontainers
        // (the reuse hash includes the network, and a new one is created with every run) and would be left running.
        var decision = ReuseDecision.decide(serviceSpec(TestDevServicesProperties.TESTCONTAINERS), () -> true, true);

        assertThat(decision.effective()).isEqualTo(ReuseStrategy.NONE);
        assertThat(decision.reason()).contains("doesn't combine with the shared network").contains("arconia.dev.services.network.enabled");
    }

    @Test
    void whenFrameworkStrategyWithSharedNetworkThenReuseStrategyIsInEffect() {
        enableDevMode();

        var decision = ReuseDecision.decide(serviceSpec(TestDevServicesProperties.FRAMEWORK), () -> false, true);

        assertThat(decision.effective()).isEqualTo(ReuseStrategy.FRAMEWORK);
    }

    private static DevServiceDefinition serviceSpec(DevServicesProperties properties) {
        return new DevServiceSpec()
                .name("postgres")
                .title("Test Dev Service")
                .properties(properties)
                .container(TestPostgresContainer.class, TestPostgresContainer::new)
                .build();
    }

}
