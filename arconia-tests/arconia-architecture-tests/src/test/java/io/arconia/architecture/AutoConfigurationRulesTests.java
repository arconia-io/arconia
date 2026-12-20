package io.arconia.architecture;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionMessage;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

import static io.arconia.architecture.RuleAssertions.assertNoViolation;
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

    @Test
    void repeatedReturnTypeIsReported() {
        assertViolation(AutoConfigurationRules.missingBeanConditionsDoNotRepeatTheReturnType, RepeatedReturnType.class,
                "repeats its return type");
    }

    @Test
    void conditionThatDiffersFromTheReturnTypeIsIgnored() {
        assertNoViolation(AutoConfigurationRules.missingBeanConditionsDoNotRepeatTheReturnType, MeaningfulConditions.class);
    }

    @AutoConfiguration
    static final class NonPublicAutoConfiguration {}

    static class RepeatedReturnType {

        @Bean
        @ConditionalOnMissingBean(String.class)
        String bean() {
            return "bean";
        }

    }

    static class MeaningfulConditions {

        @Bean
        @ConditionalOnMissingBean
        String defaultType() {
            return "bean";
        }

        @Bean
        @ConditionalOnMissingBean(CharSequence.class)
        String parentType() {
            return "bean";
        }

        @Bean
        @ConditionalOnMissingBean(value = String.class, name = "namedBean")
        String namedBean() {
            return "bean";
        }

        @Bean
        @ConditionalOnMissingBean(List.class)
        List<String> genericType() {
            return List.of("bean");
        }

    }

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
