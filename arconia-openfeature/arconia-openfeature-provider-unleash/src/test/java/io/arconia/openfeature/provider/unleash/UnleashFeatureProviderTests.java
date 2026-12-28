package io.arconia.openfeature.provider.unleash;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.ErrorCode;
import dev.openfeature.sdk.FlagEvaluationDetails;
import dev.openfeature.sdk.ImmutableContext;
import dev.openfeature.sdk.OpenFeatureAPI;
import dev.openfeature.sdk.ProviderState;
import dev.openfeature.sdk.Value;
import dev.openfeature.sdk.exceptions.FatalError;
import dev.openfeature.sdk.exceptions.GeneralError;

import io.micrometer.observation.ObservationRegistry;
import io.micrometer.observation.tck.TestObservationRegistry;
import io.micrometer.observation.tck.TestObservationRegistryAssert;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.json.BasicJsonTester;
import org.springframework.util.unit.DataSize;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

/**
 * Unit tests for {@link UnleashFeatureProvider}, against a stand-in for Unleash.
 */
class UnleashFeatureProviderTests {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final UnleashStub unleash = new UnleashStub();

    private final BasicJsonTester json = new BasicJsonTester(getClass());

    private final OpenFeatureAPI api = OpenFeatureAPI.createIsolated();

    @AfterEach
    void shutdown() {
        api.shutdown();
        unleash.close();
    }

    @Test
    void whenFlagsFetchedThenProviderIsReadyAndEvaluatesBooleans() {
        Client client = register(provider());
        assertThat(client.getProviderState()).isEqualTo(ProviderState.READY);
        assertThat(api.getProviderMetadata().getName()).isEqualTo("unleash");
        assertThat(client.getBooleanValue("book-management", false)).isTrue();
        assertThat(client.getBooleanValue("reporting", true)).isFalse();
    }

    @Test
    void whenFlagUnknownThenDefaultValueWithFlagNotFound() {
        Client client = register(provider());
        FlagEvaluationDetails<Boolean> details = client.getBooleanDetails("unknown", true);
        assertThat(details.getValue()).isTrue();
        assertThat(details.getErrorCode()).isEqualTo(ErrorCode.FLAG_NOT_FOUND);
        assertThat(client.getStringDetails("unknown", "default").getErrorCode()).isEqualTo(ErrorCode.FLAG_NOT_FOUND);
    }

    @Test
    void whenTargetingKeySetThenItIsTheUnleashUserId() {
        Client client = register(provider());
        assertThat(client.getBooleanValue("beta", false, new ImmutableContext("user-1"))).isTrue();
        assertThat(client.getBooleanValue("beta", true, new ImmutableContext("user-2"))).isFalse();
        assertThat(client.getBooleanValue("beta", true)).isFalse();
    }

    @Test
    void whenAttributesSetThenTheyAreUnleashContextProperties() {
        Client client = register(provider());
        assertThat(client.getBooleanValue("order-management", false, new ImmutableContext(Map.of("tenantId", new Value("acme"))))).isTrue();
        assertThat(client.getBooleanValue("order-management", true, new ImmutableContext(Map.of("tenantId", new Value("other"))))).isFalse();
        assertThat(client.getBooleanValue("order-management", true)).isFalse();
    }

    @Test
    void whenVariantHasPayloadThenItIsConvertedToTheRequestedType() {
        Client client = register(provider());
        FlagEvaluationDetails<String> banner = client.getStringDetails("banner", "default");
        assertThat(banner.getValue()).isEqualTo("Hello");
        assertThat(banner.getVariant()).isEqualTo("blue");
        assertThat(client.getIntegerValue("page-size", 10)).isEqualTo(50);
        assertThat(client.getDoubleValue("page-size", 10.0)).isEqualTo(50.0);
        assertThat(client.getObjectValue("page-size", new Value()).asInteger()).isEqualTo(50);
        assertThat(client.getObjectValue("layout", new Value()).asStructure().getValue("columns").asInteger()).isEqualTo(3);
        assertThat(client.getObjectValue("banner", new Value()).asString()).isEqualTo("Hello");
    }

    @Test
    void whenNumberPayloadBeyondTheRangeOfDoubleThenItIsReturnedExactly() {
        Client client = register(provider());
        assertThat(client.getLongValue("quota", 0L)).isEqualTo(9007199254740993L);
        assertThat(client.getObjectValue("quota", new Value()).asObject()).isEqualTo(9007199254740993L);
    }

    @Test
    void whenVariantHasNoPayloadThenTextIsItsNameAndNumbersAreMismatches() {
        Client client = register(provider());
        assertThat(client.getStringValue("plain", "default")).isEqualTo("simple");
        assertThat(client.getObjectValue("plain", new Value()).asString()).isEqualTo("simple");
        FlagEvaluationDetails<Integer> details = client.getIntegerDetails("plain", 7);
        assertThat(details.getValue()).isEqualTo(7);
        assertThat(details.getErrorCode()).isEqualTo(ErrorCode.TYPE_MISMATCH);
        assertThat(client.getIntegerDetails("banner", 7).getErrorCode()).isEqualTo(ErrorCode.TYPE_MISMATCH);
    }

    @Test
    void whenFlagOffOrWithoutVariantsThenDefaultValueApplies() {
        Client client = register(provider());
        FlagEvaluationDetails<String> off = client.getStringDetails("reporting", "default");
        assertThat(off.getValue()).isEqualTo("default");
        assertThat(off.getReason()).isEqualTo("DISABLED");
        assertThat(off.getErrorCode()).isNull();
        FlagEvaluationDetails<String> noVariants = client.getStringDetails("no-variants", "default");
        assertThat(noVariants.getValue()).isEqualTo("default");
        assertThat(noVariants.getReason()).isEqualTo("DEFAULT");
    }

    @Test
    void whenFlagsUnchangedThenConditionalRequestsAreSentAndNoEventIsEmitted() {
        Client client = register(provider());
        List<String> events = recordEvents(client);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(unleash.getRequests()).hasSizeGreaterThan(3));
        assertThat(unleash.getRequests().getFirst().ifNoneMatch()).isNull();
        assertThat(unleash.getRequests().get(1).ifNoneMatch()).isNotNull();
        assertThat(events).doesNotContain("changed", "stale", "error");
    }

    @Test
    void whenFlagDependsOnTheTimeThenTheClockDecidesEvenOnAWholeMinute() {
        Client before = register(builder().clock(Clock.fixed(Instant.parse("2026-12-31T23:59:00Z"), ZoneOffset.UTC)).build());
        assertThat(before.getBooleanValue("campaign", true)).isFalse();

        Client after = register(builder().clock(Clock.fixed(Instant.parse("2027-01-01T10:15:00Z"), ZoneOffset.UTC)).build());
        assertThat(after.getBooleanValue("campaign", false)).isTrue();
    }

    @Test
    void whenFlagsChangeThenTheyAreAppliedAndAnEventIsEmitted() {
        Client client = register(provider());
        List<String> events = recordEvents(client);
        assertThat(client.getBooleanValue("reporting", true)).isFalse();

        unleash.changeFeatures(UnleashStub.FEATURES.replace("\"name\": \"reporting\", \"enabled\": false", "\"name\": \"reporting\", \"enabled\": true"));

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getBooleanValue("reporting", false)).isTrue());
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(events).contains("changed"));
    }

    @Test
    void whenUnleashBecomesUnreachableThenStaleThenErrorThenReadyAgain() {
        Client client = register(provider());
        List<String> events = recordEvents(client);

        unleash.respondWith(503);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.ERROR));
        // The SDK changes the state first and tells the listeners on another thread.
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(events).containsSubsequence("stale", "error"));
        // The last flags the provider received are still served.
        assertThat(client.getBooleanValue("book-management", false)).isTrue();

        unleash.respondWith(200);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.READY));
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(events).containsSubsequence("stale", "error", "ready"));
    }

    @Test
    void whenUnleashUnreachableWithinTheGracePeriodThenStaleOnly() {
        Client client = register(builder().gracePeriod(Duration.ofMinutes(5)).build());
        unleash.respondWith(503);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.STALE));
        await().during(Duration.ofMillis(500)).atMost(TIMEOUT).until(() -> client.getProviderState() == ProviderState.STALE);
        assertThat(client.getBooleanValue("book-management", false)).isTrue();
    }

    @Test
    void whenUnleashUnreachableAtStartupThenErrorUntilItIsReachable() {
        unleash.respondWith(503);
        UnleashFeatureProvider provider = provider();

        assertThatThrownBy(() -> api.setProviderAndWait(provider))
                .isInstanceOf(GeneralError.class)
                .hasMessage("The feature flags could not be fetched from Unleash: Unleash responded with HTTP status 503");
        Client client = api.getClient();
        assertThat(client.getProviderState()).isEqualTo(ProviderState.ERROR);
        assertThat(client.getBooleanValue("book-management", false)).isFalse();

        unleash.respondWith(200);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.READY));
        assertThat(client.getBooleanValue("book-management", false)).isTrue();
    }

    @Test
    void whenUnleashCannotBeConnectedToAtStartupThenError() {
        unleash.close();
        assertThatThrownBy(() -> api.setProviderAndWait(provider()))
                .isInstanceOf(GeneralError.class)
                .hasMessageStartingWith("The feature flags could not be fetched from Unleash: ");
    }

    @Test
    void whenApiTokenRejectedAtStartupThenFatalAndNoMoreFetching() throws InterruptedException {
        unleash.respondWith(401);
        assertThatThrownBy(() -> api.setProviderAndWait(provider()))
                .isInstanceOf(FatalError.class)
                .hasMessage("Unleash rejected the API token with HTTP status 401");
        assertThat(api.getClient().getProviderState()).isEqualTo(ProviderState.FATAL);
        Thread.sleep(300);
        assertThat(unleash.getRequests()).hasSize(1);
    }

    @Test
    void whenApiTokenRejectedLaterThenErrorAndFetchingGoesOnAfterTheLongestWait() {
        Client client = register(builder().longestBackOff(Duration.ofMillis(500)).build());
        List<String> events = recordEvents(client);

        unleash.respondWith(403);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.ERROR));
        // The SDK changes the state first and tells the listeners on another thread.
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(events).containsSubsequence("stale", "error"));
        assertThat(client.getBooleanValue("book-management", false)).isTrue();

        unleash.respondWith(200);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.READY));
    }

    @Test
    void whenProviderWaitsLongerBetweenFetchesThenTheGracePeriodStillEnds() {
        Client client = register(builder().gracePeriod(Duration.ofMillis(300)).build());
        unleash.respondWith(404);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.STALE));
        int requests = unleash.getRequests().size();

        // The next fetch is five minutes away, and the error doesn't wait for it.
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.ERROR));
        assertThat(unleash.getRequests()).hasSize(requests);
    }

    @Test
    void whenUnleashAnswersNotFoundThenTheProviderWaitsTheLongest() throws InterruptedException {
        Client client = register(provider());
        unleash.respondWith(404);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.STALE));
        int requests = unleash.getRequests().size();
        Thread.sleep(500);
        assertThat(unleash.getRequests()).hasSize(requests);
    }

    @Test
    void whenUnleashKeepsFailingThenTheProviderWaitsLongerAfterEachFailure() throws InterruptedException {
        register(provider());
        unleash.respondWith(503);
        int before = unleash.getRequests().size();
        Thread.sleep(1000);
        // At a fixed interval, there would be about 20 fetches in that time.
        assertThat(unleash.getRequests().size() - before).isBetween(2, 8);
    }

    @Test
    void whenFlagsCannotBeReadThenTheLastOnesAreKeptAndReportedAsStale() {
        Client client = register(builder().gracePeriod(Duration.ofMinutes(5)).build());
        unleash.changeFeatures("not json");
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.STALE));
        assertThat(client.getBooleanValue("book-management", false)).isTrue();

        unleash.changeFeatures("{}");
        await().during(Duration.ofMillis(300)).atMost(TIMEOUT).until(() -> client.getProviderState() == ProviderState.STALE);

        unleash.changeFeatures(UnleashStub.FEATURES);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.READY));
    }

    @Test
    void whenResponseTooLargeAtStartupThenError() {
        assertThatThrownBy(() -> api.setProviderAndWait(builder().maxResponseSize(DataSize.ofBytes(100)).build()))
                .isInstanceOf(GeneralError.class)
                .hasMessage("The feature flags could not be fetched from Unleash: Unleash returned more feature flags than the 100 bytes the provider accepts");
        assertThat(api.getClient().getBooleanValue("book-management", false)).isFalse();
    }

    @Test
    void whenResponseTooLargeAndItsLengthIsNotAnnouncedThenError() {
        unleash.respondWithoutLength();
        assertThatThrownBy(() -> api.setProviderAndWait(builder().maxResponseSize(DataSize.ofBytes(100)).build()))
                .isInstanceOf(GeneralError.class)
                .hasMessageEndingWith("Unleash returned more feature flags than the 100 bytes the provider accepts");
    }

    @Test
    void whenResponseAsLargeAsAcceptedThenItIsRead() {
        unleash.respondWithoutLength();
        int size = UnleashStub.FEATURES.getBytes(StandardCharsets.UTF_8).length;
        Client client = register(builder().maxResponseSize(DataSize.ofBytes(size)).build());
        assertThat(client.getBooleanValue("book-management", false)).isTrue();
    }

    @Test
    void whenResponseBecomesTooLargeThenTheLastFlagsAreKeptAndTheProviderWaitsTheLongest() throws InterruptedException {
        int size = UnleashStub.FEATURES.getBytes(StandardCharsets.UTF_8).length;
        Client client = register(builder().maxResponseSize(DataSize.ofBytes(size)).build());

        unleash.changeFeatures(UnleashStub.FEATURES + " ");
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.STALE));
        assertThat(client.getBooleanValue("book-management", false)).isTrue();
        int requests = unleash.getRequests().size();
        Thread.sleep(500);
        assertThat(unleash.getRequests()).hasSize(requests);
    }

    @Test
    void whenFlagsFetchedThenTheyAreKeptInTheBackupFile(@TempDir Path directory) throws Exception {
        Path backupFile = directory.resolve("flags.json");
        register(builder().backupFile(backupFile).build());
        assertThat(Files.readString(backupFile)).isEqualTo(UnleashStub.FEATURES);

        String changed = UnleashStub.FEATURES.replace("\"name\": \"reporting\", \"enabled\": false", "\"name\": \"reporting\", \"enabled\": true");
        unleash.changeFeatures(changed);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(Files.readString(backupFile)).isEqualTo(changed));
    }

    @Test
    void whenUnleashUnreachableAtStartupThenTheBackupIsServedAsStaleUntilUnleashIsReachable(@TempDir Path directory) throws Exception {
        Path backupFile = Files.writeString(directory.resolve("flags.json"), UnleashStub.FEATURES);
        unleash.respondWith(503);

        Client client = api.getClient();
        List<String> events = recordEvents(client);
        api.setProviderAndWait(builder().backupFile(backupFile).gracePeriod(Duration.ofMinutes(5)).build());
        assertThat(client.getBooleanValue("book-management", false)).isTrue();
        assertThat(client.getBooleanValue("reporting", true)).isFalse();

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.STALE));
        assertThat(client.getBooleanValue("book-management", false)).isTrue();

        unleash.respondWith(200);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.READY));
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(events).containsSubsequence("stale", "ready"));
    }

    @Test
    void whenUnleashStaysUnreachableAfterStartingFromTheBackupThenError(@TempDir Path directory) throws Exception {
        Path backupFile = Files.writeString(directory.resolve("flags.json"), UnleashStub.FEATURES);
        unleash.respondWith(503);

        Client client = register(builder().backupFile(backupFile).build());
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(client.getProviderState()).isEqualTo(ProviderState.ERROR));
        assertThat(client.getBooleanValue("book-management", false)).isTrue();
    }

    @Test
    void whenUnleashUnreachableAtStartupAndNoBackupYetThenError(@TempDir Path directory) {
        unleash.respondWith(503);
        assertThatThrownBy(() -> api.setProviderAndWait(builder().backupFile(directory.resolve("flags.json")).build()))
                .isInstanceOf(GeneralError.class)
                .hasMessage("The feature flags could not be fetched from Unleash: Unleash responded with HTTP status 503");
    }

    @Test
    void whenBackupCannotBeUnderstoodThenItIsIgnored(@TempDir Path directory) throws Exception {
        Path backupFile = Files.writeString(directory.resolve("flags.json"), "not json");
        unleash.respondWith(503);
        assertThatThrownBy(() -> api.setProviderAndWait(builder().backupFile(backupFile).build())).isInstanceOf(GeneralError.class);
        assertThat(api.getClient().getBooleanValue("book-management", false)).isFalse();
    }

    @Test
    void whenApiTokenRejectedAtStartupThenFatalEvenWithABackup(@TempDir Path directory) throws Exception {
        Path backupFile = Files.writeString(directory.resolve("flags.json"), UnleashStub.FEATURES);
        unleash.respondWith(401);
        assertThatThrownBy(() -> api.setProviderAndWait(builder().backupFile(backupFile).build())).isInstanceOf(FatalError.class);
        assertThat(api.getClient().getProviderState()).isEqualTo(ProviderState.FATAL);
    }

    @Test
    void whenBackupCannotBeWrittenThenTheProviderWorksWithoutIt(@TempDir Path directory) throws Exception {
        Path blocker = Files.writeString(directory.resolve("blocker"), "");
        Client client = register(builder().backupFile(blocker.resolve("flags.json")).build());
        assertThat(client.getProviderState()).isEqualTo(ProviderState.READY);
        assertThat(client.getBooleanValue("book-management", false)).isTrue();
    }

    @Test
    void whenObservationsNotEnabledThenTheCallsToUnleashAreNotObserved() {
        TestObservationRegistry observationRegistry = TestObservationRegistry.create();
        register(builder(observationRegistry).build());
        assertThat(unleash.getRequests()).isNotEmpty();
        TestObservationRegistryAssert.assertThat(observationRegistry).doesNotHaveAnyObservation();
    }

    @Test
    void whenObservationsEnabledThenEachCallToUnleashIsObservedByItsPath() {
        TestObservationRegistry observationRegistry = TestObservationRegistry.create();
        Client client = register(builder(observationRegistry).observationsEnabled(true).projectName("library").namePrefix("book")
                .metricsInterval(Duration.ofMillis(50)).build());
        client.getBooleanValue("book-management", false);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(unleash.getMetrics()).isNotEmpty());
        TestObservationRegistryAssert.assertThat(observationRegistry)
                .hasAnObservation(observation -> observation.hasLowCardinalityKeyValue("uri", "/api/client/features?project={project}&namePrefix={namePrefix}"))
                .hasAnObservation(observation -> observation.hasLowCardinalityKeyValue("uri", "/api/client/register"))
                .hasAnObservation(observation -> observation.hasLowCardinalityKeyValue("uri", "/api/client/metrics"));
    }

    private UnleashFeatureProvider.Builder builder(ObservationRegistry observationRegistry) {
        return builder().restClientBuilder(RestClient.builder().baseUrl(unleash.getApiUrl()).observationRegistry(observationRegistry));
    }

    @Test
    void whenProjectAndPrefixSetThenTheyFilterTheFetch() {
        register(builder().projectName("library").namePrefix("book-").build());
        assertThat(unleash.getRequests().getFirst().query()).isEqualTo("project=library&namePrefix=book-");
    }

    @Test
    void whenRequestsSentThenTheyIdentifyTheApplication() {
        register(provider());
        UnleashStub.Request request = unleash.getRequests().getFirst();
        assertThat(request.query()).isNull();
        assertThat(request.header("UNLEASH-APPNAME")).isEqualTo("library");
        assertThat(request.header("UNLEASH-INSTANCEID")).isEqualTo("instance-1");
        assertThat(request.header("UNLEASH-CONNECTION-ID")).isNotBlank();
        assertThat(request.header("UNLEASH-SDK")).startsWith("arconia-openfeature-provider-unleash:");
        assertThat(request.header("Unleash-Client-Spec")).isNotBlank();
        assertThat(request.header("UNLEASH-INTERVAL")).isEqualTo("50");
        assertThat(request.header("Authorization")).isEqualTo("secret-token");
        assertThat(request.header("Accept")).isEqualTo("application/json");
    }

    @Test
    void whenMetricsEnabledThenApplicationRegistersAndUsageIsSent() {
        Client client = register(builder().metricsInterval(Duration.ofMillis(50)).build());
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(unleash.getRegistrations()).hasSize(1));
        var registration = json.from(unleash.getRegistrations().getFirst());
        assertThat(registration).isEqualToJson("""
                {
                    "appName": "library",
                    "instanceId": "instance-1",
                    "interval": 50
                }
                """);
        assertThat(registration).extractingJsonPathStringValue("$.sdkVersion").startsWith("arconia-openfeature-provider-unleash:");
        assertThat(registration).extractingJsonPathArrayValue("$.strategies").contains("default", "userWithId");
        assertThat(registration).extractingJsonPathStringValue("$.started").isNotBlank();
        assertThat(registration).extractingJsonPathStringValue("$.yggdrasilVersion").isNotBlank();
        assertThat(registration).extractingJsonPathStringValue("$.specVersion").isNotBlank();
        assertThat(unleash.getUsageRequests().getFirst().header("UNLEASH-INTERVAL")).isEqualTo("50");
        assertThat(unleash.getMetrics()).isEmpty();

        client.getBooleanValue("book-management", false);
        client.getBooleanValue("book-management", false);
        client.getBooleanValue("reporting", false);
        client.getStringValue("banner", "default");

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(String.join("", unleash.getMetrics())).contains("book-management", "reporting", "banner"));
        String usage = unleash.getMetrics().stream().filter(body -> body.contains("book-management")).findFirst().orElseThrow();
        assertThat(json.from(usage)).isEqualToJson("""
                {
                    "appName": "library",
                    "instanceId": "instance-1",
                    "bucket": {
                        "toggles": {
                            "book-management": { "yes": 2, "no": 0 }
                        }
                    }
                }
                """);
        assertThat(json.from(usage)).extractingJsonPathStringValue("$.bucket.start").isNotBlank();
        assertThat(json.from(usage)).extractingJsonPathStringValue("$.bucket.stop").isNotBlank();
        // The application registers once, and nothing is sent while no flag is evaluated.
        assertThat(unleash.getRegistrations()).hasSize(1);
    }

    @Test
    void whenRegistrationNotAcceptedThenItIsTriedAgain() {
        unleash.respondToUsageWith(503);
        register(builder().metricsInterval(Duration.ofMillis(50)).build());
        await().during(Duration.ofMillis(300)).atMost(TIMEOUT).until(() -> unleash.getRegistrations().isEmpty());

        unleash.respondToUsageWith(202);
        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(unleash.getRegistrations()).hasSize(1));
    }

    @Test
    void whenMetricsDisabledThenNothingIsSent() throws InterruptedException {
        Client client = register(builder().metricsEnabled(false).metricsInterval(Duration.ofMillis(50)).build());
        client.getBooleanValue("book-management", false);
        Thread.sleep(300);
        assertThat(unleash.getRegistrations()).isEmpty();
        assertThat(unleash.getMetrics()).isEmpty();
    }

    @Test
    void whenShutDownThenFetchingStops() throws InterruptedException {
        register(provider());
        api.shutdown();
        Thread.sleep(200);
        int requests = unleash.getRequests().size();
        Thread.sleep(300);
        assertThat(unleash.getRequests()).hasSize(requests);
    }

    @Test
    void whenShutDownDuringTheFirstFetchThenFetchingNeverStarts() throws InterruptedException {
        UnleashFeatureProvider provider = provider();
        // As when the application stops while the first fetch runs in the background.
        provider.shutdown();
        provider.initialize(new ImmutableContext());
        Thread.sleep(300);
        assertThat(unleash.getRequests()).hasSize(1);
    }

    @Test
    void whenRequiredSettingsMissingThenThrow() {
        assertThatThrownBy(() -> UnleashFeatureProvider.builder().appName("library").instanceId("instance-1").build())
                .isInstanceOf(IllegalArgumentException.class).hasMessage("restClientBuilder cannot be null");
        assertThatThrownBy(() -> builder().appName(" ").build())
                .isInstanceOf(IllegalArgumentException.class).hasMessage("appName cannot be null or empty");
        assertThatThrownBy(() -> builder().fetchInterval(Duration.ZERO).build())
                .isInstanceOf(IllegalArgumentException.class).hasMessage("fetchInterval must be at least one millisecond");
        assertThatThrownBy(() -> builder().fetchInterval(Duration.ofNanos(500)).build())
                .isInstanceOf(IllegalArgumentException.class).hasMessage("fetchInterval must be at least one millisecond");
        assertThatThrownBy(() -> builder().metricsInterval(Duration.ofNanos(500)).build())
                .isInstanceOf(IllegalArgumentException.class).hasMessage("metricsInterval must be at least one millisecond");
        assertThatThrownBy(() -> builder().maxResponseSize(DataSize.ofBytes(0)).build())
                .isInstanceOf(IllegalArgumentException.class).hasMessage("maxResponseSize must be between one byte and 2GB");
        assertThatThrownBy(() -> builder().maxResponseSize(DataSize.ofGigabytes(2)).build())
                .isInstanceOf(IllegalArgumentException.class).hasMessage("maxResponseSize must be between one byte and 2GB");
    }

    private UnleashFeatureProvider.Builder builder() {
        return UnleashFeatureProvider.builder()
                .restClientBuilder(RestClient.builder().baseUrl(unleash.getApiUrl()).defaultHeader("Authorization", "secret-token"))
                .appName("library")
                .instanceId("instance-1")
                .fetchInterval(Duration.ofMillis(50))
                .gracePeriod(Duration.ofMillis(150));
    }

    private UnleashFeatureProvider provider() {
        return builder().build();
    }

    private Client register(UnleashFeatureProvider provider) {
        api.setProviderAndWait(provider);
        return api.getClient();
    }

    private static List<String> recordEvents(Client client) {
        List<String> events = new CopyOnWriteArrayList<>();
        client.onProviderConfigurationChanged(details -> events.add("changed"));
        client.onProviderStale(details -> events.add("stale"));
        client.onProviderError(details -> events.add("error"));
        client.onProviderReady(details -> events.add("ready"));
        return events;
    }

}
