package io.arconia.architecture;

import java.util.List;

import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;

import org.springframework.util.ObjectUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks that a rule catches the code that breaks it, since a rule that checks nothing passes too.
 */
final class RuleAssertions {

    private RuleAssertions() {}

    /**
     * @param relatedTypes other types the rule needs to know about to check the given one
     */
    static void assertViolation(ArchRule rule, Class<?> type, String expectedMessage, Class<?>... relatedTypes) {
        assertThat(violations(rule, ObjectUtils.addObjectToArray(relatedTypes, type))).anySatisfy(violation -> assertThat(violation).contains(expectedMessage));
    }

    static void assertNoViolation(ArchRule rule, Class<?> type) {
        assertThat(violations(rule, type)).isEmpty();
    }

    private static List<String> violations(ArchRule rule, Class<?>... types) {
        return rule.evaluate(new ClassFileImporter().importClasses(types)).getFailureReport().getDetails();
    }

}
