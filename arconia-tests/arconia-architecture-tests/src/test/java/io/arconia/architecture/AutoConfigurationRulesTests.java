package io.arconia.architecture;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionMessage;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

import static io.arconia.architecture.RuleAssertions.assertViolation;

/**
 * Tests for {@link AutoConfigurationRules}.
 */
class AutoConfigurationRulesTests {

    @Test
    void nonPublicAutoConfigurationIsReported() {
        assertViolation(AutoConfigurationRules.autoConfigurationsArePublicAndFinal, NonPublicAutoConfiguration.class,
                "does not have modifier PUBLIC");
    }

    @Test
    void nonFinalAutoConfigurationIsReported() {
        assertViolation(AutoConfigurationRules.autoConfigurationsArePublicAndFinal, BrokenAutoConfiguration.class,
                "does not have modifier FINAL");
    }

    @Test
    void publicMethodIsReported() {
        assertViolation(AutoConfigurationRules.autoConfigurationsHaveNoPublicMethods, BrokenAutoConfiguration.class,
                "publicBean()");
    }

    @Test
    void publicConditionIsReported() {
        assertViolation(AutoConfigurationRules.conditionsAreNotPublic, PublicCondition.class, "PublicCondition");
    }

    @Test
    void privateReturnTypeIsReported() {
        assertViolation(AutoConfigurationRules.beanMethodsDoNotReturnPrivateTypes, BrokenAutoConfiguration.class,
                "privateTypeBean()");
    }

    @Test
    void nonStaticPostProcessorIsReported() {
        assertViolation(AutoConfigurationRules.postProcessorBeanMethodsAreStatic, BrokenAutoConfiguration.class,
                "postProcessor()");
    }

    @AutoConfiguration
    static final class NonPublicAutoConfiguration {}

    @AutoConfiguration
    public static class BrokenAutoConfiguration {

        @Bean
        public String publicBean() {
            return "public";
        }

        @Bean
        PrivateType privateTypeBean() {
            return new PrivateType();
        }

        @Bean
        BeanPostProcessor postProcessor() {
            return new BeanPostProcessor() {};
        }

        private static class PrivateType {}

    }

    public static class PublicCondition extends SpringBootCondition {

        @Override
        public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return ConditionOutcome.match(ConditionMessage.empty());
        }

    }

}
