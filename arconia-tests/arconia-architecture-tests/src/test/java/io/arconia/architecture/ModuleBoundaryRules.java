package io.arconia.architecture;

import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Rules about what the modules can depend on.
 */
final class ModuleBoundaryRules {

    @ArchTest
    static final ArchRule noReactiveTypes = noClasses()
            .should().dependOnClassesThat().resideInAnyPackage(
                    "io.r2dbc..",
                    "org.reactivestreams..",
                    "org.springframework.http.client.reactive..",
                    "org.springframework.http.server.reactive..",
                    "org.springframework.web.reactive..",
                    "reactor..")
            .because("Arconia targets the servlet stack (ADR 2)");

    @ArchTest
    static final ArchRule testcontainersModulesDoNotUseSpring = noClasses()
            .that().resideInAPackage("io.arconia.testcontainers..")
            .should().dependOnClassesThat().resideInAPackage("org.springframework..")
            .because("they work in any Java project using Testcontainers (ADR 9)");

    @ArchTest
    static final ArchRule semanticConventionsWorkWithAnyOpenTelemetrySetup = noClasses()
            .that().resideInAPackage("io.arconia.observation..")
            .should().dependOnClassesThat().resideInAnyPackage("io.arconia.opentelemetry..", "io.opentelemetry.sdk..")
            .because("they work with any OpenTelemetry setup of the application (ADR 12)");

    @ArchTest
    static final ArchRule devUiServerIsNotUsedByOtherModules = noClasses()
            .that().resideOutsideOfPackage("io.arconia.dev.ui.server..")
            .should().dependOnClassesThat().resideInAPackage("io.arconia.dev.ui.server..")
            .because("libraries contribute to the Dev UI through its API alone (ADR 15)");

    private ModuleBoundaryRules() {}

}
