package io.arconia.architecture;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks the configuration metadata of all the Arconia modules, which IDEs use to document the properties.
 */
class ConfigurationMetadataTests {

    /**
     * A property inherited from a class in another module has no description, even when that class
     * has Javadoc. Describe it in {@code META-INF/additional-spring-configuration-metadata.json}.
     * The deprecated properties are left out, since their metadata names the replacement instead.
     */
    @Test
    void propertiesHaveADescription() throws IOException {
        List<Map<String, Object>> properties = arconiaProperties();

        assertThat(properties).isNotEmpty();
        assertThat(properties)
                .filteredOn(property -> !property.containsKey("description") && !property.containsKey("deprecation"))
                .extracting(property -> property.get("name"))
                .as("properties without a description")
                .isEmpty();
    }

    private static List<Map<String, Object>> arconiaProperties() throws IOException {
        var resources = new PathMatchingResourcePatternResolver()
                .getResources("classpath*:META-INF/spring-configuration-metadata.json");
        List<Map<String, Object>> properties = new ArrayList<>();
        for (var resource : resources) {
            try (var metadata = resource.getInputStream()) {
                List<Map<String, Object>> candidates = JsonPath.read(metadata, "$.properties");
                candidates.stream()
                        .filter(property -> property.get("name").toString().startsWith("arconia."))
                        .forEach(properties::add);
            }
        }
        return properties;
    }

}
