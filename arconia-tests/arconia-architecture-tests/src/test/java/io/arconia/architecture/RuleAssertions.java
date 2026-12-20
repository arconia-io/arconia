package io.arconia.architecture;

import java.util.List;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks that a rule catches the code that breaks it, since a rule that checks nothing passes too.
 */
final class RuleAssertions {

    private RuleAssertions() {}

    static void assertViolation(ArchRule rule, Class<?> type, String expectedMessage) {
        assertThat(violations(rule, type)).anySatisfy(violation -> assertThat(violation).contains(expectedMessage));
    }

    static void assertNoViolation(ArchRule rule, Class<?> type) {
        assertThat(violations(rule, type)).isEmpty();
    }

    private static List<String> violations(ArchRule rule, Class<?> type) {
        return rule.evaluate(new ClassFileImporter().importClasses(type)).getFailureReport().getDetails();
    }

}
