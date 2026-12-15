package io.arconia.openfeature.provider;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.ErrorCode;
import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.FlagEvaluationDetails;
import dev.openfeature.sdk.Metadata;
import dev.openfeature.sdk.NoOpProvider;
import dev.openfeature.sdk.OpenFeatureAPI;
import dev.openfeature.sdk.ProviderEvaluation;
import dev.openfeature.sdk.ProviderEventDetails;
import dev.openfeature.sdk.ProviderState;
import dev.openfeature.sdk.exceptions.FatalError;
import dev.openfeature.sdk.exceptions.GeneralError;
import dev.openfeature.sdk.exceptions.OpenFeatureError;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import io.arconia.openfeature.TestFeatureProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/**
 * Unit tests for {@link CompositeFeatureProvider}.
 */
@ExtendWith(OutputCaptureExtension.class)
class CompositeFeatureProviderTests {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final OpenFeatureAPI api = OpenFeatureAPI.createIsolated();

    private final TestFeatureProvider first = new TestFeatureProvider("first").flag("shared", "from-first").flag("only-first", true);

    private final TestFeatureProvider second = new TestFeatureProvider("second").flag("shared", "from-second").flag("only-second", true);

    @AfterEach
    void shutdown() {
        api.shutdown();
    }

    @Test
    void whenSeveralProvidersKnowAFlagThenTheFirstOneSuppliesIt() {
        Client client = register();
        assertThat(client.getProviderState()).isEqualTo(ProviderState.READY);
        assertThat(client.getStringValue("shared", "default")).isEqualTo("from-first");
    }

    @Test
    void whenProviderDoesNotKnowAFlagThenTheNextOneIsAsked() {
        Client client = register();
        assertThat(client.getBooleanValue("only-second", false)).isTrue();
    }

    @Test
    void whenNoProviderKnowsAFlagThenDefaultValueWithFlagNotFound() {
        Client client = register();
        FlagEvaluationDetails<Boolean> details = client.getBooleanDetails("unknown", false);
        assertThat(details.getValue()).isFalse();
        assertThat(details.getErrorCode()).isEqualTo(ErrorCode.FLAG_NOT_FOUND);
        assertThat(details.getErrorMessage()).contains("first, second");
    }

    @Test
    void whenProviderReportsAnotherErrorThenTheNextOneIsNotAsked() {
        second.flag("only-first", "not a boolean");
        first.flag("shared", 42);
        Client client = register();
        FlagEvaluationDetails<String> details = client.getStringDetails("shared", "default");
        assertThat(details.getValue()).isEqualTo("default");
        assertThat(details.getErrorCode()).isEqualTo(ErrorCode.TYPE_MISMATCH);
    }

    @Test
    void whenProviderFailsToInitializeThenTheOthersStillServeFlags() {
        first.failingWith(new GeneralError("not reachable"));
        var composite = new CompositeFeatureProvider(api, List.of(first, second));

        assertThatThrownBy(() -> api.setProviderAndWait(composite))
                .isInstanceOf(OpenFeatureError.class)
                .hasMessageContaining("'first' (not reachable)");

        Client client = api.getClient();
        assertThat(client.getProviderState()).isEqualTo(ProviderState.ERROR);
        assertThat(api.getClient("first").getProviderState()).isEqualTo(ProviderState.ERROR);
        assertThat(api.getClient("second").getProviderState()).isEqualTo(ProviderState.READY);
        assertThat(client.getBooleanValue("only-second", false)).isTrue();
    }

    @Test
    void whenFailedProviderRecoversThenTheCompositeIsReadyAgain() {
        first.failingWith(new GeneralError("not reachable"));
        var composite = new CompositeFeatureProvider(api, List.of(first, second));
        assertThatThrownBy(() -> api.setProviderAndWait(composite)).isInstanceOf(OpenFeatureError.class);
        Client client = api.getClient();

        first.emitProviderReady(ProviderEventDetails.builder().build());

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.READY));
        assertThat(client.getStringValue("shared", "default")).isEqualTo("from-first");
    }

    @Test
    void whenProviderBecomesStaleOrFailsThenTheCompositeFollows() {
        Client client = register();
        List<String> events = new CopyOnWriteArrayList<>();
        client.onProviderStale(details -> events.add("stale"));
        client.onProviderError(details -> events.add("error"));
        client.onProviderReady(details -> events.add("ready"));

        second.emitProviderStale(ProviderEventDetails.builder().message("no answer").build());
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.STALE));

        second.emitProviderError(ProviderEventDetails.builder().errorCode(ErrorCode.GENERAL).build());
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.ERROR));

        second.emitProviderReady(ProviderEventDetails.builder().build());
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.READY));
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(events).containsSubsequence("stale", "error", "ready"));
    }

    @Test
    void whenProviderReportsAFatalErrorThenItIsSkipped() {
        Client client = register();

        first.emitProviderError(ProviderEventDetails.builder().errorCode(ErrorCode.PROVIDER_FATAL).build());

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.ERROR));
        assertThat(client.getStringValue("shared", "default")).isEqualTo("from-second");
        assertThat(client.getBooleanValue("only-first", false)).isFalse();
    }

    @Test
    void whenEveryProviderFailsFatallyThenTheCompositeFailsFatally() {
        first.failingWith(new FatalError("token rejected"));
        second.failingWith(new FatalError("token rejected"));
        var composite = new CompositeFeatureProvider(api, List.of(first, second));

        assertThatThrownBy(() -> api.setProviderAndWait(composite)).isInstanceOf(FatalError.class);
        assertThat(api.getClient().getProviderState()).isEqualTo(ProviderState.FATAL);
    }

    @Test
    void whenFlagsOfAProviderChangeThenTheCompositeReportsIt() {
        Client client = register();
        List<List<String>> changes = new CopyOnWriteArrayList<>();
        client.onProviderConfigurationChanged(details -> changes.add(details.getFlagsChanged()));

        second.emitProviderConfigurationChanged(ProviderEventDetails.builder().flagsChanged(List.of("only-second")).build());

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(changes).containsExactly(List.of("only-second")));
    }

    @Test
    void whenProviderAnswersFlagNotFoundWithoutThrowingThenTheNextOneIsAsked() {
        var quiet = new QuietProvider();
        api.setProviderAndWait(new CompositeFeatureProvider(api, List.of(quiet, second)));
        Client client = api.getClient();

        assertThat(client.getBooleanValue("only-second", false)).isTrue();
        assertThat(client.getBooleanDetails("unknown", false).getErrorCode()).isEqualTo(ErrorCode.FLAG_NOT_FOUND);
    }

    @Test
    void whenEventTrackedThenEveryProviderGetsIt() {
        Client client = register();

        client.track("checkout");

        assertThat(first.getTrackedEvents()).containsExactly("checkout");
        assertThat(second.getTrackedEvents()).containsExactly("checkout");
    }

    @Test
    void whenProviderFailsToTrackThenTheOthersStillGetTheEvent(CapturedOutput output) {
        first.failingToTrack();
        Client client = register();

        client.track("checkout");

        assertThat(second.getTrackedEvents()).containsExactly("checkout");
        assertThat(output).contains("OpenFeature provider 'first' failed to track 'checkout': tracking is down");
    }

    @Test
    void whenProviderIsNotServingFlagsThenItGetsNoTrackedEvents() {
        first.failingWith(new FatalError("token rejected"));
        var composite = new CompositeFeatureProvider(api, List.of(first, second));
        assertThatThrownBy(() -> api.setProviderAndWait(composite)).isInstanceOf(OpenFeatureError.class);

        api.getClient().track("checkout");

        assertThat(first.getTrackedEvents()).isEmpty();
        assertThat(second.getTrackedEvents()).containsExactly("checkout");
    }

    @Test
    void whenStateOfAProviderChangesQuicklyThenTheCompositeEndsInTheLastState() {
        Client client = register();
        for (int i = 0; i < 50; i++) {
            second.emitProviderStale(ProviderEventDetails.builder().build()).await();
            second.emitProviderReady(ProviderEventDetails.builder().build()).await();
        }
        await().atMost(TIMEOUT).during(Duration.ofMillis(200))
                .untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.READY));
    }

    @Test
    void whenClientAskedForTheDomainOfAProviderThenThatProviderAloneIsUsed() {
        register();
        Client client = api.getClient("second");
        assertThat(client.getStringValue("shared", "default")).isEqualTo("from-second");
        assertThat(client.getBooleanValue("only-first", false)).isFalse();
    }

    @Test
    void whenApiShutDownThenEveryProviderIsShutDown() {
        register();
        api.shutdown();
        await().atMost(TIMEOUT).untilAsserted(() -> {
            assertThat(first.getShutdowns()).isEqualTo(1);
            assertThat(second.getShutdowns()).isEqualTo(1);
        });
    }

    @Test
    void whenNoProvidersThenThrow() {
        assertThatThrownBy(() -> new CompositeFeatureProvider(api, List.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("providers cannot be null or empty");
    }

    /**
     * A provider without flags, which answers with a result instead of an exception.
     */
    private static final class QuietProvider extends NoOpProvider {

        @Override
        public Metadata getMetadata() {
            return () -> "quiet";
        }

        @Override
        public ProviderEvaluation<Boolean> getBooleanEvaluation(String key, Boolean defaultValue, EvaluationContext context) {
            return ProviderEvaluation.<Boolean>builder().value(defaultValue).errorCode(ErrorCode.FLAG_NOT_FOUND).build();
        }

    }

    private Client register() {
        var composite = new CompositeFeatureProvider(api, List.of(first, second));
        api.setProviderAndWait(composite);
        assertThat(composite.getProviderNames()).containsExactly("first", "second");
        return api.getClient();
    }

}
