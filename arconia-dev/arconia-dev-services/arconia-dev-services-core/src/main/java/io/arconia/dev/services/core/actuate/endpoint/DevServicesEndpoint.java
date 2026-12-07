package io.arconia.dev.services.core.actuate.endpoint;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.actuate.endpoint.OperationResponseBody;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.actuate.endpoint.annotation.Selector;

import io.arconia.core.annotations.Incubating;
import io.arconia.dev.services.api.registration.ContainerInfo;
import io.arconia.dev.services.api.registration.DevServiceLink;
import io.arconia.dev.services.api.registration.DevServiceRegistration;

/**
 * Endpoint for exposing dev services information.
 */
@Incubating
@Endpoint(id = "devservices")
public class DevServicesEndpoint {

    private final Map<String, DevServiceRegistration> registrations;

    public DevServicesEndpoint(Map<String, DevServiceRegistration> registrations) {
        this.registrations = Collections.unmodifiableMap(new LinkedHashMap<>(registrations));
    }

    @ReadOperation
    public DevServicesDescriptor devServices() {
        Map<String, ServiceInfo> services = new LinkedHashMap<>();
        registrations.forEach((name, registration) -> services.put(name, toServiceInfo(registration)));
        return new DevServicesDescriptor(services);
    }

    @ReadOperation
    @Nullable
    public ServiceInfo devService(@Selector String name) {
        DevServiceRegistration registration = registrations.get(name);
        if (registration == null) {
            // A null result is mapped to a 404 response.
            return null;
        }
        return toServiceInfo(registration);
    }

    private static ServiceInfo toServiceInfo(DevServiceRegistration registration) {
        return new ServiceInfo(registration.getName(), registration.getTitle(), registration.getDescription(),
                registration.getDocumentation(), registration.getCategory(), registration.getOrigin(),
                registration.getLinks(), registration.getContainerInfo());
    }

    /**
     * Description of the dev services of the application, by name.
     */
    public record DevServicesDescriptor(Map<String, ServiceInfo> services) implements OperationResponseBody {}

    public record ServiceInfo(
            String name,
            String title,
            @Nullable
            String description,
            @Nullable
            String documentation,
            @Nullable
            String category,
            DevServiceRegistration.Origin origin,
            List<DevServiceLink> links,
            @Nullable
            ContainerInfo containerInfo
    ) implements OperationResponseBody {}

}
