package io.arconia.dev.services.lgtm;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.mock.env.MockEnvironment;
import org.testcontainers.grafana.LgtmStackContainer;
import org.testcontainers.utility.DockerImageName;

import io.arconia.observation.opentelemetry.ai.autoconfigure.OpenTelemetryAiConventionsAutoConfiguration;
import io.arconia.observation.opentelemetry.autoconfigure.GrpcConventionsAutoConfiguration;
import io.arconia.observation.opentelemetry.autoconfigure.HttpConventionsAutoConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests for {@link LgtmDashboards}.
 */
class LgtmDashboardsTests {

    private static final String CONTRIBUTED_DASHBOARD = "spring-boot.json";

    private static final DockerImageName IMAGE_NAME = DockerImageName.parse(new LgtmDevServicesProperties().getImageName())
            .asCompatibleSubstituteFor(LgtmDevServicesAutoConfiguration.COMPATIBLE_IMAGE_NAME);

    private final ResourceLoader resourceLoader = new DefaultResourceLoader();

    private final LgtmDevServicesProperties.Dashboards options = new LgtmDevServicesProperties.Dashboards();

    @Nested
    class BuiltInDashboards {

        @Test
        void openTelemetryJvmDashboardWithOpenTelemetryConventions() {
            var dashboards = LgtmDashboards.collect(openTelemetryConventions(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("jvm-opentelemetry.json")
                    .doesNotContain("jvm-micrometer.json");
        }

        @Test
        void openTelemetryJvmDashboardWithConventionsInAnotherForm() {
            var environment = new MockEnvironment().withProperty("management.observations.conventions", "OPEN_TELEMETRY");

            var dashboards = LgtmDashboards.collect(environment, resourceLoader, options);

            assertThat(dashboards.dashboards().keySet()).contains("jvm-opentelemetry.json");
        }

        @Test
        void micrometerJvmDashboardWithoutConventionsProperty() {
            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("jvm-micrometer.json")
                    .doesNotContain("jvm-opentelemetry.json");
        }

        @Test
        void micrometerJvmDashboardWithMicrometerConventions() {
            var environment = new MockEnvironment().withProperty("management.observations.conventions", "micrometer");

            var dashboards = LgtmDashboards.collect(environment, resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("jvm-micrometer.json")
                    .doesNotContain("jvm-opentelemetry.json");
        }

        @Test
        void openTelemetryHttpDashboardsWithOpenTelemetryConventions() {
            var dashboards = LgtmDashboards.collect(openTelemetryConventions(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("http-server-opentelemetry.json", "http-client-opentelemetry.json")
                    .doesNotContain("http-server-micrometer.json", "http-client-micrometer.json");
        }

        @Test
        void micrometerHttpDashboardsWithoutConventionsProperty() {
            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("http-server-micrometer.json", "http-client-micrometer.json")
                    .doesNotContain("http-server-opentelemetry.json", "http-client-opentelemetry.json");
        }

        @Test
        void micrometerHttpClientDashboardWithoutArconiaConventions() {
            var resourceLoader = new DefaultResourceLoader(new FilteredClassLoader(HttpConventionsAutoConfiguration.class));

            var dashboards = LgtmDashboards.collect(openTelemetryConventions(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("http-server-opentelemetry.json", "http-client-micrometer.json")
                    .doesNotContain("http-server-micrometer.json", "http-client-opentelemetry.json");
        }

        @Test
        void openTelemetryHttpServerDashboardForSpringWebFlux() {
            var resourceLoader = new DefaultResourceLoader(new FilteredClassLoader("org.springframework.web.servlet"));

            var dashboards = LgtmDashboards.collect(openTelemetryConventions(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("http-server-opentelemetry.json")
                    .doesNotContain("http-server-micrometer.json");
        }

        @Test
        void micrometerHttpServerDashboardForSpringWebFlux() {
            var resourceLoader = new DefaultResourceLoader(new FilteredClassLoader("org.springframework.web.servlet"));

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("http-server-micrometer.json")
                    .doesNotContain("http-server-opentelemetry.json");
        }

        @Test
        void openTelemetryGrpcDashboardsWithOpenTelemetryConventions() {
            var dashboards = LgtmDashboards.collect(openTelemetryConventions(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("grpc-server-opentelemetry.json", "grpc-client-opentelemetry.json")
                    .doesNotContain("grpc-server-micrometer.json", "grpc-client-micrometer.json");
        }

        @Test
        void micrometerGrpcDashboardsWithoutConventionsProperty() {
            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("grpc-server-micrometer.json", "grpc-client-micrometer.json")
                    .doesNotContain("grpc-server-opentelemetry.json", "grpc-client-opentelemetry.json");
        }

        @Test
        void micrometerGrpcDashboardsWithoutArconiaConventions() {
            var resourceLoader = new DefaultResourceLoader(new FilteredClassLoader(GrpcConventionsAutoConfiguration.class));

            var dashboards = LgtmDashboards.collect(openTelemetryConventions(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("grpc-server-micrometer.json", "grpc-client-micrometer.json")
                    .doesNotContain("grpc-server-opentelemetry.json", "grpc-client-opentelemetry.json");
        }

        @Test
        void noGrpcDashboardsWithoutGrpc() {
            var resourceLoader = new DefaultResourceLoader(new FilteredClassLoader("org.springframework.boot.grpc"));

            var dashboards = LgtmDashboards.collect(openTelemetryConventions(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .noneMatch(name -> name.startsWith("grpc-"));
        }

        @Test
        void grpcServerDashboardOnlyWithGrpcServer() {
            var resourceLoader = new DefaultResourceLoader(new FilteredClassLoader("org.springframework.boot.grpc.server"));

            var dashboards = LgtmDashboards.collect(openTelemetryConventions(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("grpc-client-opentelemetry.json")
                    .doesNotContain("grpc-server-opentelemetry.json", "grpc-server-micrometer.json");
        }

        @Test
        void noHttpServerDashboardWithoutWebFramework() {
            var resourceLoader = new DefaultResourceLoader(
                    new FilteredClassLoader("org.springframework.web.servlet", "org.springframework.web.reactive"));

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .doesNotContain("http-server-micrometer.json", "http-server-opentelemetry.json");
        }

        @Test
        void micrometerHttpClientDashboardForWebClient() {
            var resourceLoader = new DefaultResourceLoader(new FilteredClassLoader("org.springframework.boot.restclient"));

            var dashboards = LgtmDashboards.collect(openTelemetryConventions(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .contains("http-client-micrometer.json")
                    .doesNotContain("http-client-opentelemetry.json");
        }

        @Test
        void noHttpClientDashboardWithoutObservedHttpClient() {
            var resourceLoader = new DefaultResourceLoader(
                    new FilteredClassLoader("org.springframework.boot.restclient", "org.springframework.boot.webclient"));

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet())
                    .doesNotContain("http-client-micrometer.json", "http-client-opentelemetry.json");
        }

        @Test
        void loggingDashboardWhenLogbackPresent() {
            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet()).contains("logging.json");
        }

        @Test
        void noLoggingDashboardWhenLogbackAbsent() {
            var resourceLoader = new DefaultResourceLoader(new FilteredClassLoader("ch.qos.logback.classic"));

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet()).doesNotContain("logging.json");
        }

        @Test
        void genAiDashboardWhenOpenTelemetryAiConventionsPresent() {
            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet()).contains("genai-opentelemetry.json");
        }

        @Test
        void noGenAiDashboardWhenOpenTelemetryAiConventionsAbsent() {
            var resourceLoader = new DefaultResourceLoader(new FilteredClassLoader(OpenTelemetryAiConventionsAutoConfiguration.class));

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards().keySet()).doesNotContain("genai-opentelemetry.json");
        }

        @Test
        void noGenAiDashboardWhenOpenTelemetryAiConventionsDisabled() {
            var environment = new MockEnvironment()
                    .withProperty("arconia.observations.conventions.opentelemetry.ai.enabled", "false");

            var dashboards = LgtmDashboards.collect(environment, resourceLoader, options);

            assertThat(dashboards.dashboards().keySet()).doesNotContain("genai-opentelemetry.json");
        }

        @Test
        void builtInDashboardsAreReadable() {
            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards().values())
                    .filteredOn(resource -> resource instanceof ClassPathResource)
                    .isNotEmpty()
                    .allSatisfy(resource -> assertThat(resource.exists()).isTrue());
        }

        @Test
        void builtInDashboardsHaveUniqueTitles() throws IOException {
            // Applications on different conventions can share one Grafana, which then lists the
            // versions of a dashboard for each of them side by side.
            List<String> titles = new ArrayList<>();
            for (var dashboard : LgtmDashboards.BUILT_IN) {
                var resource = new ClassPathResource(LgtmDashboards.BUILT_IN_LOCATION + "/" + dashboard.fileName());
                titles.add(JsonPath.read(resource.getContentAsString(StandardCharsets.UTF_8), "$.spec.title"));
            }

            assertThat(titles).hasSize(LgtmDashboards.BUILT_IN.size()).doesNotHaveDuplicates();
        }

    }

    @Nested
    class ContributedDashboards {

        @Test
        void dashboardsUnderConventionalLocationAreCollected() {
            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards()).containsKey(CONTRIBUTED_DASHBOARD);
            assertThat(dashboards.dashboards().get(CONTRIBUTED_DASHBOARD).getFilename()).isEqualTo(CONTRIBUTED_DASHBOARD);
        }

        @Test
        void duplicateFileNamesKeepTheFirstDashboard(@TempDir Path tempDir) throws Exception {
            var first = new ClassPathResource(LgtmDashboards.CONTRIBUTED_LOCATION + "/" + CONTRIBUTED_DASHBOARD);
            var duplicate = new FileSystemResource(Files.writeString(tempDir.resolve(CONTRIBUTED_DASHBOARD), "{}"));
            var resourceLoader = new PathMatchingResourcePatternResolver() {
                @Override
                public Resource[] getResources(String locationPattern) {
                    return new Resource[] { first, duplicate };
                }
            };

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards()).containsEntry(CONTRIBUTED_DASHBOARD, first);
        }

    }

    @Nested
    class Switches {

        @Test
        void provisioningEnabledByDefault() {
            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.enabled()).isTrue();
            assertThat(dashboards.dashboards()).isNotEmpty();
        }

        @Test
        void nothingCollectedWhenDisabled() {
            options.setEnabled(false);

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.enabled()).isFalse();
            assertThat(dashboards.dashboards()).isEmpty();
        }

        @Test
        void onlyContributedDashboardsWhenBuiltInDisabled() {
            options.getBuiltIn().setEnabled(false);

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.enabled()).isTrue();
            assertThat(dashboards.dashboards().keySet()).containsExactly(CONTRIBUTED_DASHBOARD);
        }

    }

    @Nested
    class HomeDashboard {

        @Test
        void builtInHomeDashboardByDefault() {
            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.dashboards()).containsKey(LgtmDashboards.DEFAULT_HOME);
            assertThat(dashboards.home()).isEqualTo(LgtmDashboards.DEFAULT_HOME);
            try (var container = new LgtmStackContainer(IMAGE_NAME)) {
                dashboards.applyTo(container);
                assertThat(container.getEnvMap()).containsEntry(LgtmDashboards.HOME_DASHBOARD_ENV,
                        LgtmDashboards.CONTAINER_DASHBOARDS_PATH + "/" + LgtmDashboards.DEFAULT_HOME);
            }
        }

        @Test
        void noHomeDashboardWhenBuiltInDisabled() {
            options.getBuiltIn().setEnabled(false);

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.home()).isNull();
            try (var container = new LgtmStackContainer(IMAGE_NAME)) {
                dashboards.applyTo(container);
                assertThat(container.getEnvMap()).doesNotContainKey(LgtmDashboards.HOME_DASHBOARD_ENV);
            }
        }

        @Test
        void homeDashboardPointsAtProvisionedFile() {
            options.setHome(CONTRIBUTED_DASHBOARD);

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.home()).isEqualTo(CONTRIBUTED_DASHBOARD);
            try (var container = new LgtmStackContainer(IMAGE_NAME)) {
                dashboards.applyTo(container);
                assertThat(container.getEnvMap()).containsEntry(LgtmDashboards.HOME_DASHBOARD_ENV,
                        LgtmDashboards.CONTAINER_DASHBOARDS_PATH + "/" + CONTRIBUTED_DASHBOARD);
            }
        }

        @Test
        void emptyHomeDashboardMeansTheBuiltInOne() {
            options.setHome("");

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.home()).isEqualTo(LgtmDashboards.DEFAULT_HOME);
        }

        @Test
        void homeDashboardMustBeProvisioned() {
            options.setHome("missing.json");

            assertThatThrownBy(() -> LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("missing.json")
                    .hasMessageContaining(CONTRIBUTED_DASHBOARD);
        }

        @Test
        void homeDashboardIgnoredWhenDisabled() {
            options.setEnabled(false);
            options.setHome("missing.json");

            var dashboards = LgtmDashboards.collect(new MockEnvironment(), resourceLoader, options);

            assertThat(dashboards.home()).isNull();
        }

    }

    private static MockEnvironment openTelemetryConventions() {
        return new MockEnvironment().withProperty("management.observations.conventions", "open-telemetry");
    }

}
