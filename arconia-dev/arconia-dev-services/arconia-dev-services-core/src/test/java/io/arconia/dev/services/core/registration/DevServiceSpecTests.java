package io.arconia.dev.services.core.registration;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.NullUnmarked;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.ssl.SslBundle;

import io.arconia.core.ArconiaDocumentation;
import io.arconia.dev.services.api.config.ResourceMapping;
import io.arconia.dev.services.api.config.ReuseStrategy;
import io.arconia.dev.services.api.config.VolumeMapping;
import io.arconia.dev.services.core.TestDevServicesProperties;
import io.arconia.dev.services.core.TestSslDevServicesProperties;
import io.arconia.dev.services.core.registration.DevServiceDefinition.LinkDefinition;
import io.arconia.dev.services.core.registration.DevServiceDefinition.PortBinding;
import io.arconia.dev.services.core.registration.DevServicesTestSupport.TestPostgresContainer;
import io.arconia.dev.services.core.ssl.DevServiceSslConfigurer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

/**
 * Unit tests for {@link DevServiceSpec}.
 */
class DevServiceSpecTests {

    @Nested
    class Build {

        @Test
        void definitionCarriesTheDescriptionDocumentationAndIconOfTheSpec() {
            DevServiceDefinition definition = completeSpec()
                    .description("A database for tests.")
                    .documentation("https://example.org/docs/postgres/")
                    .icon("database")
                    .registeredBy(DevServiceSpecTests.class)
                    .build();

            assertThat(definition.description()).isEqualTo("A database for tests.");
            assertThat(definition.documentation()).isEqualTo("https://example.org/docs/postgres/");
            assertThat(definition.icon()).isEqualTo("database");
        }

        @Test
        void devServiceOfArconiaWithoutDocumentationLinksToItsPageInTheDocumentationOfArconia() {
            assertThat(completeSpec().registeredBy(DevServiceSpecTests.class).build().documentation())
                    .isEqualTo(ArconiaDocumentation.url("dev-services/postgres/"));
        }

        @Test
        void propertiesPrefixIsTheOneThePropertiesOfTheDevServiceAreDeclaredWith() {
            assertThat(completeSpec().properties(new AnnotatedProperties()).build().propertiesPrefix())
                    .isEqualTo("acme.dev.services.fancydb");
            assertThat(completeSpec().build().propertiesPrefix()).isNull();
        }

        @Test
        void whenIconOrDocumentationIsInvalidThenThrowNamingTheService() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> completeSpec().icon("Database").build())
                    .withMessage("Dev Service 'postgres': icon must contain only lowercase letters, digits, and single dashes between them: Database");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> completeSpec().documentation("docs.acme.io/fancydb").build())
                    .withMessage("Dev Service 'postgres': documentation must be an HTTP or HTTPS URL: docs.acme.io/fancydb");
            // The same rule as the registration applies, so a URL it would reject fails here, naming the service.
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> completeSpec().documentation("https://").build())
                    .withMessage("Dev Service 'postgres': documentation must be an HTTP or HTTPS URL: https://");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> completeSpec().documentation("http://docs.acme.io/fancy db").build())
                    .withMessage("Dev Service 'postgres': documentation must be an HTTP or HTTPS URL: http://docs.acme.io/fancy db");
        }

        @Test
        void devServiceFromElsewhereHasNoDocumentationUnlessItSetsOne() {
            assertThat(completeSpec().registeredBy(String.class).build().documentation()).isNull();
            assertThat(completeSpec().build().documentation()).isNull();
            assertThat(completeSpec().build().description()).isNull();
            assertThat(completeSpec().build().icon()).isNull();
        }

        @Test
        void whenSpecIsCompleteThenDefinitionCarriesItsValues() {
            DevServiceDefinition definition = completeSpec()
                    .category("jdbc")
                    .serviceConnectionName("postgres")
                    .build();

            assertThat(definition.name()).isEqualTo("postgres");
            assertThat(definition.title()).isEqualTo("Test Dev Service");
            assertThat(definition.category()).isEqualTo("jdbc");
            assertThat(definition.properties()).isSameAs(TestDevServicesProperties.DEFAULT);
            assertThat(definition.containerType()).isEqualTo(TestPostgresContainer.class);
            assertThat(definition.containerSupplier().get()).isInstanceOf(TestPostgresContainer.class);
            assertThat(definition.serviceConnectionName()).isEqualTo("postgres");
            assertThat(definition.links()).isEmpty();
        }

        @Test
        void whenOptionalValuesAreNotSetThenDefinitionHasDefaults() {
            DevServiceDefinition definition = completeSpec().build();

            assertThat(definition.category()).isNull();
            assertThat(definition.serviceConnectionName()).isNull();
        }

        @Test
        void whenNameIsNullThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().name(null)::build)
                    .withMessageContaining("Dev Service name cannot be null or empty");
        }

        @Test
        void whenNameIsEmptyThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().name("")::build)
                    .withMessageContaining("Dev Service name cannot be null or empty");
        }

        @ParameterizedTest
        @ValueSource(strings = { "Fancy_DB", "fancy db", "fancy--db", "-fancydb", "fancydb-" })
        void whenNameIsInvalidThenThrow(String name) {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().name(name)::build)
                    .withMessageContaining(
                            "Dev Service name must contain only lowercase letters, digits, and single dashes between them: " + name);
        }

        @ParameterizedTest
        @ValueSource(strings = { "fancydb", "fancy-db", "fancy-db-2", "db2" })
        void whenNameIsValidThenBuild(String name) {
            assertThat(completeSpec().name(name).build().name()).isEqualTo(name);
        }

        @Test
        void whenTitleIsMissingThenThrowNamingTheService() {
            DevServiceSpec spec = new DevServiceSpec()
                    .name("postgres")
                    .properties(TestDevServicesProperties.DEFAULT)
                    .container(TestPostgresContainer.class, TestPostgresContainer::new);

            assertThatIllegalArgumentException()
                    .isThrownBy(spec::build)
                    .withMessageContaining("Dev Service 'postgres': title cannot be null or empty");
        }

        @Test
        void whenPropertiesAreMissingThenThrow() {
            DevServiceSpec spec = new DevServiceSpec()
                    .name("postgres")
                    .title("Test Dev Service")
                    .container(TestPostgresContainer.class, TestPostgresContainer::new);

            assertThatIllegalArgumentException()
                    .isThrownBy(spec::build)
                    .withMessageContaining("Dev Service 'postgres': properties cannot be null");
        }

        @Test
        void whenContainerIsMissingThenThrow() {
            DevServiceSpec spec = new DevServiceSpec()
                    .name("postgres")
                    .title("Test Dev Service")
                    .properties(TestDevServicesProperties.DEFAULT);

            assertThatIllegalArgumentException()
                    .isThrownBy(spec::build)
                    .withMessageContaining("Dev Service 'postgres': container type cannot be null");
        }

        @Test
        void whenContainerTypeIsNullThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().container(null, TestPostgresContainer::new)::build)
                    .withMessageContaining("container type cannot be null");
        }

        @Test
        void whenContainerSupplierIsNullThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().container(TestPostgresContainer.class, null)::build)
                    .withMessageContaining("container supplier cannot be null");
        }

        @Test
        void whenCategoryIsEmptyThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().category("")::build)
                    .withMessageContaining("Dev Service 'postgres': category cannot be empty");
        }

    }

    @Nested
    class ServiceConnection {

        @Test
        void whenServiceConnectionNameIsEmptyThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().serviceConnectionName("")::build)
                    .withMessageContaining("Dev Service 'postgres': service connection name cannot be empty");
        }

    }

    @Nested
    class Properties {

        @ParameterizedTest
        @ValueSource(strings = {"image-name", "environment", "network-aliases", "resources", "reuse-strategy", "startup-timeout", "volumes"})
        void whenAPropertyIsNullThenThrowNamingTheProperty(String property) {
            DevServiceSpec spec = completeSpec().properties(new NullReturningProperties(property));

            // A hand-written properties class may return null where the contract says it never does.
            assertThatIllegalArgumentException()
                    .isThrownBy(spec::build)
                    .withMessageContaining("Dev Service 'postgres': the '%s' property cannot be null".formatted(property));
        }

        @Test
        void whenStartupTimeoutIsNotPositiveThenThrow() {
            DevServiceSpec spec = completeSpec().properties(TestDevServicesProperties.DEFAULT.withStartupTimeout(Duration.ZERO));

            assertThatIllegalArgumentException()
                    .isThrownBy(spec::build)
                    .withMessageContaining("Dev Service 'postgres': the 'startup-timeout' property must be positive, but was: PT0S");
        }

    }

    @Nested
    class Ssl {

        @Test
        void whenSslSupportIsDeclaredThenDefinitionCarriesIt() {
            DevServiceSslConfigurer<TestPostgresContainer> configurer = (container, bundle) -> {};

            DevServiceDefinition definition = completeSpec()
                    .properties(TestSslDevServicesProperties.pem())
                    .ssl(configurer)
                    .build();

            assertThat(definition.sslConfigurer()).isSameAs(configurer);
            assertThat(definition.isSslEnabled()).isTrue();
        }

        @Test
        void whenNoSslSupportIsDeclaredThenDefinitionHasNone() {
            DevServiceDefinition definition = completeSpec().build();

            assertThat(definition.sslConfigurer()).isNull();
            assertThat(definition.isSslEnabled()).isFalse();
        }

        @Test
        void whenSslIsDisabledThenDefinitionIsNotSecured() {
            DevServiceDefinition definition = completeSpec()
                    .properties(new TestSslDevServicesProperties())
                    .ssl((TestPostgresContainer container, SslBundle bundle) -> {})
                    .build();

            assertThat(definition.isSslEnabled()).isFalse();
        }

        @Test
        void whenConfigurerIsNullThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> completeSpec().ssl(null))
                    .withMessageContaining("configurer cannot be null");
        }

        @Test
        void whenSslPropertiesAreInvalidThenBuildThrowsNamingTheService() {
            DevServiceSpec spec = completeSpec().properties(TestSslDevServicesProperties.pem());

            assertThatIllegalArgumentException()
                    .isThrownBy(spec::build)
                    .withMessageContaining("Dev Service 'postgres': the 'ssl.enabled' property is true, but the dev service declares no SSL support");
        }

    }

    @Nested
    class Disabled {

        @Test
        void whenDisabledThenTheConfigurationIsNotChecked() {
            DevServiceSpec spec = completeSpec().properties(TestDevServicesProperties.DEFAULT
                    .withEnabled(false)
                    .withPort(1234)
                    .withStartupTimeout(Duration.ZERO));

            // Disabling a dev service gets past a configuration it would otherwise reject.
            assertThat(spec.build().properties().isEnabled()).isFalse();
        }

        @Test
        void whenDisabledThenTheDeclarationIsStillChecked() {
            DevServiceSpec spec = completeSpec().port(0).properties(TestDevServicesProperties.DEFAULT.withEnabled(false));

            // A mistake in what the dev service declares is a bug, whether it's enabled or not.
            assertThatIllegalArgumentException()
                    .isThrownBy(spec::build)
                    .withMessageContaining("Dev Service 'postgres': container port must be between 1 and 65535, but was: 0");
        }

    }

    @Nested
    class Port {

        @Test
        void whenPortIsDeclaredThenDefinitionCarriesIt() {
            assertThat(completeSpec().port(5432).build().port()).isEqualTo(5432);
            assertThat(completeSpec().build().port()).isNull();
        }

        @Test
        void whenPortIsOutOfRangeThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().port(0)::build)
                    .withMessageContaining("Dev Service 'postgres': container port must be between 1 and 65535, but was: 0");
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().port(65536)::build)
                    .withMessageContaining("container port must be between 1 and 65535, but was: 65536");
        }

        @Test
        void whenFixedPortIsConfiguredWithADeclaredPortThenValid() {
            DevServiceDefinition definition = completeSpec()
                    .properties(TestDevServicesProperties.DEFAULT.withPort(1234))
                    .port(5432)
                    .build();

            assertThat(definition.properties().getPort()).isEqualTo(1234);
        }

        @Test
        void whenFixedPortIsConfiguredWithoutADeclaredPortThenThrow() {
            DevServiceSpec spec = completeSpec().properties(TestDevServicesProperties.DEFAULT.withPort(1234));

            // The property would otherwise be silently ignored.
            assertThatIllegalStateException()
                    .isThrownBy(spec::build)
                    .withMessageContaining("Dev Service 'postgres': the 'port' property is set to 1234, but the dev service declares no container port");
        }

        @Test
        void whenFixedPortIsOutOfRangeThenThrow() {
            DevServiceSpec spec = completeSpec().properties(TestDevServicesProperties.DEFAULT.withPort(70000)).port(5432);

            assertThatIllegalArgumentException()
                    .isThrownBy(spec::build)
                    .withMessageContaining("Dev Service 'postgres': the 'port' property must be between 0 and 65535, but was: 70000");
        }

        @Test
        void whenAdditionalPortsDeclaredThenKeptInOrder() {
            DevServiceDefinition definition = completeSpec()
                    .port(5432)
                    .additionalPort(8080, 1234)
                    .additionalPort(9090, 0)
                    .build();

            assertThat(definition.additionalPorts()).containsExactly(
                    new PortBinding(8080, 1234),
                    new PortBinding(9090, 0));
        }

        @Test
        void whenAdditionalPortIsOutOfRangeThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().additionalPort(0, 1234)::build)
                    .withMessageContaining("Dev Service 'postgres': additional container port must be between 1 and 65535, but was: 0");
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().additionalPort(8080, 70000)::build)
                    .withMessageContaining("Dev Service 'postgres': the host port for container port 8080 must be between 0 and 65535, but was: 70000");
        }

        @Test
        void whenContainerPortIsDeclaredTwiceThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().port(5432).additionalPort(5432, 1234)::build)
                    .withMessageContaining("Dev Service 'postgres': container port 5432 is declared more than once");
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().additionalPort(8080, 1234).additionalPort(8080, 5678)::build)
                    .withMessageContaining("container port 8080 is declared more than once");
        }

    }

    @Nested
    class Links {

        @Test
        void whenLinksDeclaredThenKeptInOrder() {
            DevServiceDefinition definition = completeSpec()
                    .link("UI", 8080)
                    .link("Docs", 8080, "/docs")
                    .build();

            assertThat(definition.links()).containsExactly(
                    new LinkDefinition("UI", 8080, ""),
                    new LinkDefinition("Docs", 8080, "/docs"));
        }

        @Test
        void whenLinkLabelIsEmptyThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().link("", 8080)::build)
                    .withMessageContaining("Dev Service 'postgres': link label cannot be null or empty");
        }

        @Test
        void whenLinkPathIsInvalidThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().link("UI", 8080, "docs")::build)
                    .withMessageContaining("Dev Service 'postgres': link path must be empty or start with '/': docs");
        }

        @Test
        void whenLinkPortIsInvalidThenThrow() {
            assertThatIllegalArgumentException()
                    .isThrownBy(completeSpec().link("UI", 0)::build)
                    .withMessageContaining("Dev Service 'postgres': link port must be between 1 and 65535, but was: 0");
        }

    }

    @ConfigurationProperties(prefix = "acme.dev.services.fancydb")
    static class AnnotatedProperties extends TestDevServicesProperties {}

    private static DevServiceSpec completeSpec() {
        return new DevServiceSpec()
                .name("postgres")
                .title("Test Dev Service")
                .properties(TestDevServicesProperties.DEFAULT)
                .container(TestPostgresContainer.class, TestPostgresContainer::new);
    }

    /**
     * Properties returning null for the one property named at construction, as a hand-written
     * properties class not honoring the contract would.
     */
    @NullUnmarked
    private static final class NullReturningProperties extends TestDevServicesProperties {

        private final String nullProperty;

        NullReturningProperties(String nullProperty) {
            this.nullProperty = nullProperty;
        }

        @Override
        public String getImageName() {
            return "image-name".equals(nullProperty) ? null : super.getImageName();
        }

        @Override
        public Map<String, String> getEnvironment() {
            return "environment".equals(nullProperty) ? null : super.getEnvironment();
        }

        @Override
        public List<String> getNetworkAliases() {
            return "network-aliases".equals(nullProperty) ? null : super.getNetworkAliases();
        }

        @Override
        public List<ResourceMapping> getResources() {
            return "resources".equals(nullProperty) ? null : super.getResources();
        }

        @Override
        public ReuseStrategy getReuseStrategy() {
            return "reuse-strategy".equals(nullProperty) ? null : super.getReuseStrategy();
        }

        @Override
        public Duration getStartupTimeout() {
            return "startup-timeout".equals(nullProperty) ? null : super.getStartupTimeout();
        }

        @Override
        public List<VolumeMapping> getVolumes() {
            return "volumes".equals(nullProperty) ? null : super.getVolumes();
        }

    }

}
