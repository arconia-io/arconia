package io.arconia.dev.services.core.registration;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Exception thrown when multiple dev services in the same category are active simultaneously.
 * Only one dev service per category may be enabled at a time.
 */
final class MultipleDevServicesException extends RuntimeException {

    private final String category;

    private final Map<String, String> disablingProperties;

    /**
     * Create the exception for the given category, from the name of each dev service in it and
     * the property that disables it, such as {@code arconia.dev.services.postgresql.enabled=false}.
     */
    MultipleDevServicesException(String category, Map<String, String> disablingProperties) {
        super("Multiple " + category + " dev services detected: " + new TreeMap<>(disablingProperties).keySet());
        this.category = category;
        this.disablingProperties = new TreeMap<>(disablingProperties);
    }

    String getCategory() {
        return category;
    }

    List<String> getServiceNames() {
        return List.copyOf(disablingProperties.keySet());
    }

    /**
     * The property that disables each dev service, by name of the dev service.
     */
    Map<String, String> getDisablingProperties() {
        return disablingProperties;
    }

}
