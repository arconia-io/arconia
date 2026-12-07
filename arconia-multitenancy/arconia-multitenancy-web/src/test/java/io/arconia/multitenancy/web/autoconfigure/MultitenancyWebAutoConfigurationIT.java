package io.arconia.multitenancy.web.autoconfigure;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistrar;

import io.arconia.multitenancy.core.tenantdetails.Tenant;
import io.arconia.multitenancy.core.tenantdetails.TenantDetails;
import io.arconia.multitenancy.core.tenantdetails.TenantDetailsService;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for {@link MultitenancyWebAutoConfiguration} on a Servlet web server,
 * which creates the tenant filter before the regular beans. They cover tenants that
 * become known later in the startup, through a {@link DynamicPropertyRegistrar}.
 * <p>
 * No controller is defined, so a request for an accepted tenant gets a 404 response, and
 * a request for a rejected one gets a 400 response from the tenant filter.
 */
class MultitenancyWebAutoConfigurationIT {

    private static final int ACCEPTED = 404;

    private static final int REJECTED = 400;

    private static int status(int port, String tenantIdentifier) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/products"))
            .header("X-TenantId", tenantIdentifier)
            .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
            classes = CustomTenantDetailsService.Application.class)
    class CustomTenantDetailsService {

        @LocalServerPort
        int port;

        @Test
        void tenantFromDynamicPropertyRegistrarIsVerified() throws Exception {
            assertThat(status(port, "acme")).isEqualTo(ACCEPTED);
            assertThat(status(port, "beans")).isEqualTo(REJECTED);
        }

        @SpringBootConfiguration
        @EnableAutoConfiguration
        static class Application {

            @Bean
            DynamicPropertyRegistrar tenantRegistrar() {
                return registry -> registry.add("test.tenant", () -> "acme");
            }

            @Bean
            TenantDetailsService tenantDetailsService(Environment environment) {
                var tenant = Tenant.builder().identifier(environment.getRequiredProperty("test.tenant")).build();
                return new TenantDetailsService() {

                    @Override
                    public List<? extends TenantDetails> loadAllTenants() {
                        return List.of(tenant);
                    }

                    @Override
                    public @Nullable TenantDetails loadTenantByIdentifier(String identifier) {
                        return tenant.identifier().equals(identifier) ? tenant : null;
                    }

                };
            }

        }

    }

    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
            classes = PropertiesTenantDetails.Application.class,
            properties = "arconia.multitenancy.details.tenants[0].identifier=pixie")
    class PropertiesTenantDetails {

        @LocalServerPort
        int port;

        @Test
        void tenantsFromDynamicPropertyRegistrarReplaceTheConfiguredOnes() throws Exception {
            assertThat(status(port, "acme")).isEqualTo(ACCEPTED);
            assertThat(status(port, "pixie")).isEqualTo(REJECTED);
            assertThat(status(port, "beans")).isEqualTo(REJECTED);
        }

        @SpringBootConfiguration
        @EnableAutoConfiguration
        static class Application {

            @Bean
            DynamicPropertyRegistrar tenantRegistrar() {
                return registry -> registry.add("arconia.multitenancy.details.tenants[0].identifier", () -> "acme");
            }

        }

    }

}
