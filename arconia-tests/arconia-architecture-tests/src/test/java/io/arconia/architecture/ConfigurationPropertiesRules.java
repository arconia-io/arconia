package io.arconia.architecture;

import java.util.HashMap;
import java.util.HashSet;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Rules about configuration properties.
 */
final class ConfigurationPropertiesRules {

    @ArchTest
    static final ArchRule propertiesKeepTheirOrder = noClasses()
            .that(holdConfigurationProperties())
            .should().callConstructor(HashMap.class)
            .orShould().callConstructor(HashSet.class)
            .because("Spring Boot binds a property to the same kind of collection as its default value, "
                    + "so use LinkedHashMap and LinkedHashSet to keep the order of the configuration");

    private ConfigurationPropertiesRules() {}

    /**
     * Nested properties are held by the types nested in a properties class, and by the types of its fields
     * annotated with {@link NestedConfigurationProperty}.
     */
    private static DescribedPredicate<JavaClass> holdConfigurationProperties() {
        return DescribedPredicate.describe("hold configuration properties", type ->
                type.isAnnotatedWith(ConfigurationProperties.class)
                        || type.getFieldsWithTypeOfSelf().stream().anyMatch(field -> field.isAnnotatedWith(NestedConfigurationProperty.class))
                        || type.getEnclosingClass().map(holdConfigurationProperties()::test).orElse(false));
    }

}
