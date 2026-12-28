package io.arconia.openfeature.provider.properties.autoconfigure;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.openfeature.sdk.Client;
import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.FeatureProvider;
import dev.openfeature.sdk.ImmutableContext;
import dev.openfeature.sdk.NoOpProvider;
import dev.openfeature.sdk.OpenFeatureAPI;
import dev.openfeature.sdk.Value;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.core.io.ByteArrayResource;

import io.arconia.openfeature.autoconfigure.OpenFeatureAutoConfiguration;
import io.arconia.openfeature.gate.FeatureGate;
import io.arconia.openfeature.gate.FeatureNotAvailableException;
import io.arconia.openfeature.provider.properties.PropertiesFeatureProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link PropertiesFeatureProviderAutoConfiguration}.
 */
@ExtendWith(OutputCaptureExtension.class)
class PropertiesFeatureProviderAutoConfigurationTests {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PropertiesFeatureProviderAutoConfiguration.class, OpenFeatureAutoConfiguration.class));

    @Test
    void whenNoFlagsThenProviderIsNotConfigured() {
        contextRunner.run(context -> {
            assertThat(context).doesNotHaveBean(PropertiesFeatureProvider.class);
            assertThat(context.getBean(OpenFeatureAPI.class).getProvider()).isInstanceOf(NoOpProvider.class);
        });
    }

    @Test
    void whenFlagsDefinedThenProviderIsRegistered() {
        contextRunner.withPropertyValues("arconia.openfeature.flags.reporting.enabled=true", "arconia.openfeature.flags.billing.enabled=false")
                .run(context -> {
                    assertThat(context.getBean(OpenFeatureAPI.class).getProvider()).isSameAs(context.getBean(PropertiesFeatureProvider.class));
                    Client client = context.getBean(Client.class);
                    assertThat(client.getBooleanValue("reporting", false)).isTrue();
                    assertThat(client.getBooleanDetails("billing", true).getValue()).isFalse();
                    assertThat(client.getBooleanDetails("billing", true).getReason()).isEqualTo("DISABLED");
                });
    }

    @Test
    void whenCustomProviderDefinedThenDefaultBacksOff() {
        var custom = PropertiesFeatureProvider.create(Map.of(), Clock.systemUTC());
        contextRunner.withPropertyValues("arconia.openfeature.flags.reporting.enabled=true")
                .withBean(PropertiesFeatureProvider.class, () -> custom)
                .run(context -> assertThat(context.getBean(FeatureProvider.class)).isSameAs(custom));
    }

    @Test
    void whenValueDefinedThenFlagCarriesTheValue() {
        contextRunner.withPropertyValues("arconia.openfeature.flags.banner-text.value=Hello", "arconia.openfeature.flags.page-size.value=25")
                .run(context -> {
                    Client client = context.getBean(Client.class);
                    assertThat(client.getStringValue("banner-text", "default")).isEqualTo("Hello");
                    assertThat(client.getIntegerValue("page-size", 10)).isEqualTo(25);
                });
    }

    @Test
    void whenTenantConditionDefinedThenFlagIsOnForListedTenantsOnly() {
        contextRunner.withPropertyValues("arconia.openfeature.flags.reporting.when.tenant-id=acme,zeppelin").run(context -> {
            Client client = context.getBean(Client.class);
            assertThat(client.getBooleanValue("reporting", false, context("tenantId", "zeppelin"))).isTrue();
            assertThat(client.getBooleanValue("reporting", true, context("tenantId", "other"))).isFalse();
            assertThat(client.getBooleanValue("reporting", true)).isFalse();
        });
    }

    @Test
    void whenApplicationVersionConditionDefinedThenTheVersionOfTheApplicationIsCompared() {
        var runner = contextRunner.withPropertyValues(
                "arconia.openfeature.flags.reporting.when.application-version.from=2.4.0",
                "arconia.openfeature.flags.reporting.when.application-version.until=3.0.0");
        runner.withPropertyValues("spring.application.version=2.5.0-SNAPSHOT")
                .run(context -> assertThat(context.getBean(Client.class).getBooleanValue("reporting", false)).isTrue());
        runner.withPropertyValues("spring.application.version=3.0.0")
                .run(context -> assertThat(context.getBean(Client.class).getBooleanValue("reporting", true)).isFalse());
        runner.run(context -> assertThat(context.getBean(Client.class).getBooleanValue("reporting", true)).isFalse());
    }

    @Test
    void whenPeriodConditionDefinedThenTheClockBeanIsUsed() {
        var runner = contextRunner.withPropertyValues(
                "arconia.openfeature.flags.campaign.when.period.from=2027-01-01T00:00:00+01:00",
                "arconia.openfeature.flags.campaign.when.period.until=2027-03-01T00:00:00+01:00");
        runner.withBean(Clock.class, () -> Clock.fixed(Instant.parse("2026-12-31T23:30:00Z"), ZoneOffset.UTC))
                .run(context -> assertThat(context.getBean(Client.class).getBooleanValue("campaign", false)).isTrue());
        runner.withBean(Clock.class, () -> Clock.fixed(Instant.parse("2027-03-01T00:00:00Z"), ZoneOffset.UTC))
                .run(context -> assertThat(context.getBean(Client.class).getBooleanValue("campaign", true)).isFalse());
    }

    @Test
    void whenSeveralConditionsDefinedThenAllMustHold() {
        contextRunner.withPropertyValues(
                "arconia.openfeature.flags.reporting.when.tenant-id=acme",
                "arconia.openfeature.flags.reporting.when.attributes.region=dk,se",
                "arconia.openfeature.flags.reporting.when.attributes.plan=premium").run(context -> {
                    Client client = context.getBean(Client.class);
                    assertThat(client.getBooleanDetails("reporting", false, context("tenantId", "acme", "region", "se", "plan", "premium")).getReason())
                            .isEqualTo("TARGETING_MATCH");
                    assertThat(client.getBooleanValue("reporting", true, context("tenantId", "acme", "region", "se", "plan", "basic"))).isFalse();
                    assertThat(client.getBooleanValue("reporting", true, context("tenantId", "acme", "plan", "premium"))).isFalse();
                });
    }

    @Test
    void whenFlagKeyContainsDotsThenBracketsKeepThem() {
        contextRunner.withPropertyValues("arconia.openfeature.flags.[my.dotted.key].enabled=true")
                .run(context -> assertThat(context.getBean(Client.class).getBooleanValue("my.dotted.key", false)).isTrue());
    }

    @Test
    void whenVersionNotMadeOfNumbersThenStartupFailsNamingTheProperty() {
        contextRunner.withPropertyValues("arconia.openfeature.flags.reporting.when.application-version.from=latest").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .isInstanceOfSatisfying(InvalidConfigurationPropertyValueException.class, ex -> {
                        assertThat(ex.getName()).isEqualTo("arconia.openfeature.flags.reporting.when.application-version.from");
                        assertThat(ex.getValue()).isEqualTo("latest");
                    });
        });
    }

    @ParameterizedTest
    @ValueSource(strings = { "tenant-id", "attributes", "attributes.region", "attributes.[user.plan]", "application-version.from", "application-version.until", "period.from", "period.until" })
    void whenConditionEmptyThenStartupFailsNamingTheProperty(String condition) {
        String property = "arconia.openfeature.flags.reporting.when." + condition;
        contextRunner.withPropertyValues(property + "=${UNSET_VARIABLE:}").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .isInstanceOfSatisfying(InvalidConfigurationPropertyValueException.class, ex -> {
                        assertThat(ex.getName()).isEqualTo(property);
                        assertThat(ex.getReason()).contains("It must not be empty");
                    });
        });
    }

    @Test
    void whenFlagsDefinedThenStartupLogNamesEachFlagWithWhatItsConditionsLookAt(CapturedOutput output) {
        contextRunner.withPropertyValues("arconia.openfeature.flags.billing.enabled=true",
                        "arconia.openfeature.flags.reporting.when.tenant-id=acme", "arconia.openfeature.flags.reporting.when.period.until=2027-03-01T00:00:00Z",
                        "arconia.openfeature.flags.reporting.when.attributes.region=dk")
                .run(context -> assertThat(output).contains("[billing, reporting (when tenantId, period, region)]"));
    }

    @Test
    void whenAttributesEmptyInYamlThenStartupFailsNamingTheProperty() {
        contextRunner.withInitializer(yaml("""
                arconia:
                  openfeature:
                    flags:
                      reporting:
                        when:
                          attributes:
                """)).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .isInstanceOfSatisfying(InvalidConfigurationPropertyValueException.class,
                            ex -> assertThat(ex.getName()).isEqualTo("arconia.openfeature.flags.reporting.when.attributes"));
        });
    }

    @Test
    void whenAttributeValueIsWholeDecimalInYamlThenItMatchesTheWholeNumber() {
        contextRunner.withInitializer(yaml("""
                arconia:
                  openfeature:
                    flags:
                      reporting:
                        when:
                          attributes:
                            level: [1, 3.0]
                """)).run(context -> {
            Client client = context.getBean(Client.class);
            assertThat(client.getBooleanValue("reporting", false, new ImmutableContext(Map.of("level", new Value(3))))).isTrue();
            assertThat(client.getBooleanValue("reporting", false, new ImmutableContext(Map.of("level", new Value(3.0))))).isTrue();
            assertThat(client.getBooleanValue("reporting", false, new ImmutableContext(Map.of("level", new Value(2))))).isFalse();
        });
    }

    @Test
    void whenEnvironmentVariableDisablesFlagThenFlagIsOffAndKeepsItsConditions() {
        contextRunner
                .withPropertyValues("arconia.openfeature.flags.newCheckout.enabled=true", "arconia.openfeature.flags.newCheckout.when.tenant-id=acme")
                .withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(new SystemEnvironmentPropertySource(
                        StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, Map.of("ARCONIA_OPENFEATURE_FLAGS_NEWCHECKOUT_ENABLED", "false"))))
                .run(context -> {
                    Client client = context.getBean(Client.class);
                    var details = client.getBooleanDetails("newCheckout", true, new ImmutableContext(Map.of("tenantId", new Value("acme"))));
                    assertThat(details.getValue()).isFalse();
                    assertThat(details.getReason()).isEqualTo("DISABLED");
                    assertThat(context.getBean(PropertiesFeatureProvider.class).getFlags().get("newCheckout").conditions()).hasSize(1);
                });
    }

    @Test
    void whenPeriodNotAMomentThenStartupFailsNamingTheProperty() {
        contextRunner.withPropertyValues("arconia.openfeature.flags.campaign.when.period.from=tomorrow").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .isInstanceOfSatisfying(InvalidConfigurationPropertyValueException.class, ex -> {
                        assertThat(ex.getName()).isEqualTo("arconia.openfeature.flags.campaign.when.period.from");
                        assertThat(ex.getValue()).isEqualTo("tomorrow");
                    });
        });
    }

    @Test
    void whenBoundsInTheWrongOrderThenStartupFailsNamingTheProperty() {
        contextRunner.withPropertyValues(
                "arconia.openfeature.flags.[my.flag].when.application-version.from=3.0.0",
                "arconia.openfeature.flags.[my.flag].when.application-version.until=2.0.0").run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause()
                            .isInstanceOfSatisfying(InvalidConfigurationPropertyValueException.class, ex -> assertThat(ex.getName())
                                    .isEqualTo("arconia.openfeature.flags.[my.flag].when.application-version.until"));
                });
        contextRunner.withPropertyValues(
                "arconia.openfeature.flags.campaign.when.period.from=2027-03-01T00:00:00Z",
                "arconia.openfeature.flags.campaign.when.period.until=2027-01-01T00:00:00Z").run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause()
                            .isInstanceOfSatisfying(InvalidConfigurationPropertyValueException.class,
                                    ex -> assertThat(ex.getName()).isEqualTo("arconia.openfeature.flags.campaign.when.period.until"));
                });
    }

    @Test
    void whenFeatureGateUsedThenFlagsFromPropertiesDecide() {
        contextRunner.withPropertyValues("arconia.openfeature.flags.reporting.enabled=true", "arconia.openfeature.flags.billing.enabled=false")
                .withBean(GatedService.class)
                .run(context -> {
                    GatedService service = context.getBean(GatedService.class);
                    assertThat(service.reports()).isEqualTo("reports");
                    assertThatThrownBy(service::invoices).isInstanceOf(FeatureNotAvailableException.class);
                });
    }

    private static EvaluationContext context(String... namesAndValues) {
        Map<String, Value> attributes = new LinkedHashMap<>();
        for (int i = 0; i < namesAndValues.length; i += 2) {
            attributes.put(namesAndValues[i], new Value(namesAndValues[i + 1]));
        }
        return new ImmutableContext(attributes);
    }

    private static ApplicationContextInitializer<ConfigurableApplicationContext> yaml(String content) {
        return context -> {
            try {
                new YamlPropertySourceLoader().load("test", new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8)))
                        .forEach(context.getEnvironment().getPropertySources()::addLast);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        };
    }

    static class GatedService {

        @FeatureGate("reporting")
        String reports() {
            return "reports";
        }

        @FeatureGate("billing")
        String invoices() {
            return "invoices";
        }

    }

}
