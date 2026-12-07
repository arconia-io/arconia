package io.arconia.dev.services.core.actuate.endpoint;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceRegistration;
import io.arconia.dev.services.core.actuate.endpoint.DevServicesEndpoint.ServiceInfo;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link DevServicesEndpoint}.
 */
class DevServicesEndpointTests {

    private final Map<String, DevServiceRegistration> registrations = new LinkedHashMap<>();

    @Test
    void devServicesReturnsEmptyMapWhenNoRegistrations() {
        Map<String, ServiceInfo> result = endpoint().devServices().services();

        assertThat(result).isNotNull().isEmpty();
    }

    @Test
    void endpointDefensivelyCopiesRegistrationsAtConstruction() {
        DevServicesEndpoint endpoint = endpoint();
        registrations.put("postgres", registration("postgres", "PostgreSQL Database", () -> containerInfo("container-1", "postgres:18")));

        assertThat(endpoint.devServices().services()).isEmpty();
    }

    @Test
    void devServicesReturnsMultipleServicesInRegistrationOrder() {
        registrations.put("postgres", registration("postgres", "PostgreSQL Database", () -> containerInfo("container-1", "postgres:18")));
        registrations.put("docling", registration("docling", "Docling Serve", () -> containerInfo("container-2", "docling:1.10")));
        registrations.put("artemis", registration("artemis", "Artemis Broker", () -> containerInfo("container-3", "artemis:2.40")));

        Map<String, ServiceInfo> result = endpoint().devServices().services();

        assertThat(result.keySet()).containsExactly("postgres", "docling", "artemis");
        assertThat(result.get("postgres").title()).isEqualTo("PostgreSQL Database");
        assertThat(result.get("postgres").containerInfo().getImageName()).isEqualTo("postgres:18");
        assertThat(result.get("docling").title()).isEqualTo("Docling Serve");
        assertThat(result.get("docling").containerInfo().getImageName()).isEqualTo("docling:1.10");
    }

    @Test
    void devServiceReturnsServiceInfoWhenServiceExists() {
        registrations.put("postgres", registration("postgres", "PostgreSQL Database", () -> containerInfo("container-1", "postgres:18")));

        ServiceInfo result = endpoint().devService("postgres");

        assertThat(result).isNotNull();
        assertThat(result.name()).isEqualTo("postgres");
        assertThat(result.title()).isEqualTo("PostgreSQL Database");
        assertThat(result.origin()).isEqualTo(DevServiceRegistration.Origin.MANAGED);
        assertThat(result.containerInfo()).isNotNull();
        assertThat(result.containerInfo().getId()).isEqualTo("container-1");
        assertThat(result.containerInfo().getImageName()).isEqualTo("postgres:18");
        assertThat(result.containerInfo().getState()).isEqualTo("running");
        assertThat(result.containerInfo().getStatus()).isEqualTo("Up 5 minutes");
        assertThat(result.containerInfo().getNames()).containsExactly("postgres-container");
        assertThat(result.containerInfo().getLabels()).containsEntry("app", "test");
        assertThat(result.containerInfo().getPorts()).hasSize(1);
    }

    @Test
    void devServiceReturnsNullWhenServiceNotFound() {
        registrations.put("postgres", registration("postgres", "PostgreSQL Database", () -> containerInfo("container-1", "postgres:18")));

        assertThat(endpoint().devService("docling")).isNull();
    }

    @Test
    void containerInfoIsNullWhenContainerCannotBeInspected() {
        registrations.put("postgres", registration("postgres", "PostgreSQL Database", () -> null));

        assertThat(endpoint().devServices().services().get("postgres").containerInfo()).isNull();
        assertThat(endpoint().devService("postgres").containerInfo()).isNull();
    }

    private DevServicesEndpoint endpoint() {
        return new DevServicesEndpoint(registrations);
    }

    private static DevServiceRegistration registration(String name, String description, Supplier<ContainerInfo> containerInfo) {
        return DevServiceRegistration.builder()
                .name(name)
                .title(description)
                .origin(DevServiceRegistration.Origin.MANAGED)
                .containerInfo(containerInfo)
                .build();
    }

    private static ContainerInfo containerInfo(String id, String imageName) {
        return ContainerInfo.builder()
                .id(id)
                .imageName(imageName)
                .names(List.of("postgres-container"))
                .ports(List.of(new ContainerInfo.ContainerPort("0.0.0.0", 5432, 5432, "tcp")))
                .labels(Map.of("app", "test"))
                .state("running")
                .status("Up 5 minutes")
                .build();
    }

}
