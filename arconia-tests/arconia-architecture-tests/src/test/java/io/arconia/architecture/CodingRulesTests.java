package io.arconia.architecture;

import org.junit.jupiter.api.Test;

import static io.arconia.architecture.RuleAssertions.assertViolation;

/**
 * Tests for the {@link CodingRules} that don't come with ArchUnit.
 */
class CodingRulesTests {

    @Test
    void caseConversionsWithoutLocaleAreReported() {
        assertViolation(CodingRules.caseConversionsHaveALocale, CaseConversions.class, "toLowerCase()");
        assertViolation(CodingRules.caseConversionsHaveALocale, CaseConversions.class, "toUpperCase()");
    }

    static class CaseConversions {

        String lower(String value) {
            return value.toLowerCase();
        }

        String upper(String value) {
            return value.toUpperCase();
        }

    }

}
