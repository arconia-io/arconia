package io.arconia.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.junit.ArchTests;

/**
 * Checks the production code of all the Arconia modules against the architecture rules.
 */
@AnalyzeClasses(packages = "io.arconia", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTests {

    @ArchTest
    static final ArchTests apiStability = ArchTests.in(ApiStabilityRules.class);

    @ArchTest
    static final ArchTests autoConfiguration = ArchTests.in(AutoConfigurationRules.class);

    @ArchTest
    static final ArchTests coding = ArchTests.in(CodingRules.class);

    @ArchTest
    static final ArchTests configurationProperties = ArchTests.in(ConfigurationPropertiesRules.class);

    @ArchTest
    static final ArchTests devServices = ArchTests.in(DevServicesRules.class);

    @ArchTest
    static final ArchTests moduleBoundaries = ArchTests.in(ModuleBoundaryRules.class);

}
