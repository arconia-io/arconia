package io.arconia.architecture;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.service.connection.ConnectionDetailsFactory;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.util.StringUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks that the types Spring Boot discovers through a file are listed in it. A missing entry has
 * no visible effect: Spring Boot never finds the type, and the tests that refer to it directly pass.
 */
class RegistrationTests {

    private static JavaClasses productionClasses;

    @BeforeAll
    static void importProductionClasses() {
        productionClasses = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("io.arconia");
    }

    @Test
    void autoConfigurationsAreRegistered() {
        List<String> registered = StreamSupport.stream(
                        ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader()).spliterator(), false)
                .filter(name -> name.startsWith("io.arconia."))
                .toList();

        assertThat(registered).isNotEmpty().containsExactlyInAnyOrderElementsOf(
                namesOf(productionClasses.stream().filter(type -> type.isAnnotatedWith(AutoConfiguration.class))));
    }

    @Test
    void connectionDetailsFactoriesAreRegistered() throws IOException {
        List<String> registered = registeredFactories(ConnectionDetailsFactory.class);

        assertThat(registered).isNotEmpty().containsExactlyInAnyOrderElementsOf(
                namesOf(productionClasses.stream()
                        .filter(type -> type.isAssignableTo(ConnectionDetailsFactory.class))
                        .filter(type -> !type.getModifiers().contains(JavaModifier.ABSTRACT))));
    }

    private static List<String> namesOf(Stream<JavaClass> types) {
        return types.map(JavaClass::getName).toList();
    }

    private static List<String> registeredFactories(Class<?> factoryType) throws IOException {
        var resources = new PathMatchingResourcePatternResolver().getResources("classpath*:META-INF/spring.factories");
        Stream.Builder<String> names = Stream.builder();
        for (var resource : resources) {
            Properties factories = PropertiesLoaderUtils.loadProperties(resource);
            Arrays.stream(StringUtils.commaDelimitedListToStringArray(factories.getProperty(factoryType.getName())))
                    .map(String::trim)
                    .filter(name -> name.startsWith("io.arconia."))
                    .forEach(names);
        }
        return names.build().toList();
    }

}
