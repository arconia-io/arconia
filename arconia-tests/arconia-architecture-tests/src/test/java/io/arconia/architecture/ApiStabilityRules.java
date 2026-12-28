package io.arconia.architecture;

import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaMember;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import io.arconia.core.annotations.Incubating;
import io.arconia.core.annotations.Internal;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

/**
 * Rules about what is part of the API.
 */
final class ApiStabilityRules {

    @ArchTest
    static final ArchRule apiDoesNotExposeInternalTypes = classes()
            .that(arePartOfTheApi())
            .should(notExposeInternalTypes())
            .because("applications must not use internal types (ADR 1)");

    /**
     * Each entry is a stable module, or a group of them. Add the ones that become stable.
     * The OpenTelemetry entries name their packages, since the Logback and Micrometer metrics
     * bridges and the generative AI conventions, which are incubating, live next to them.
     * The OpenFeature entries name their packages too, since the Unleash provider is incubating.
     */
    private static final String[] STABLE_MODULES = {
            "io.arconia.core..",
            "io.arconia.data..",
            "io.arconia.dev.services..",
            "io.arconia.observation.opentelemetry.[autoconfigure|error|grpc|http|jvm|scheduling]..",
            "io.arconia.openfeature",
            "io.arconia.openfeature.[actuate|autoconfigure|context|gate|observation|web]..",
            "io.arconia.openfeature.provider",
            "io.arconia.openfeature.provider.properties..",
            "io.arconia.opentelemetry.[autoconfigure|exporter|test|testcontainers]..",
            "io.arconia.opentelemetry.micrometer.registry..",
            "io.arconia.testcontainers.."
    };

    @ArchTest
    static final ArchRule incubatingModulesHaveNoIncubatingTypes = noClasses()
            .that().resideOutsideOfPackages(STABLE_MODULES)
            .should().beAnnotatedWith(Incubating.class)
            .because("everything is incubating in an incubating module, and the marker is for the exceptions "
                    + "in a stable one (ADR 1)");

    @ArchTest
    static final ArchRule incubatingModulesHaveNoIncubatingMethods = noMethods()
            .that().areDeclaredInClassesThat().resideOutsideOfPackages(STABLE_MODULES)
            .should().beAnnotatedWith(Incubating.class)
            .because("everything is incubating in an incubating module, and the marker is for the exceptions "
                    + "in a stable one (ADR 1)");

    private ApiStabilityRules() {}

    private static DescribedPredicate<JavaClass> arePartOfTheApi() {
        return DescribedPredicate.describe("are part of the API", type ->
                withEnclosingTypes(type).allMatch(candidate -> candidate.getModifiers().contains(JavaModifier.PUBLIC))
                        && !isInternal(type));
    }

    private static ArchCondition<JavaClass> notExposeInternalTypes() {
        return new ArchCondition<>("not expose internal types") {

            @Override
            public void check(JavaClass type, ConditionEvents events) {
                Stream.concat(type.getRawSuperclass().stream(), type.getRawInterfaces().stream())
                        .filter(ApiStabilityRules::isInternal)
                        .forEach(parent -> events.add(SimpleConditionEvent.violated(type,
                                "%s has the internal parent %s".formatted(type.getName(), parent.getName()))));
                type.getMembers().stream()
                        .filter(isPartOfTheApi())
                        .forEach(member -> member.getAllInvolvedRawTypes().stream()
                                .filter(ApiStabilityRules::isInternal)
                                .forEach(exposed -> events.add(SimpleConditionEvent.violated(member,
                                        "%s exposes the internal type %s".formatted(member.getFullName(), exposed.getName())))));
            }

        };
    }

    private static Predicate<JavaMember> isPartOfTheApi() {
        return member -> (member.getModifiers().contains(JavaModifier.PUBLIC)
                || member.getModifiers().contains(JavaModifier.PROTECTED))
                && !member.getModifiers().contains(JavaModifier.SYNTHETIC)
                && !member.isAnnotatedWith(Internal.class);
    }

    /**
     * The internal marker on a type applies to the types nested in it.
     */
    private static boolean isInternal(JavaClass type) {
        return withEnclosingTypes(type).anyMatch(candidate -> candidate.isAnnotatedWith(Internal.class));
    }

    private static Stream<JavaClass> withEnclosingTypes(JavaClass type) {
        return Stream.iterate(Optional.of(type), Optional::isPresent, current -> current.flatMap(JavaClass::getEnclosingClass))
                .flatMap(Optional::stream);
    }

}
