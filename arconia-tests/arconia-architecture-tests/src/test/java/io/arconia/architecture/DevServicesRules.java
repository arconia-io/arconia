package io.arconia.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

import org.springframework.boot.context.properties.ConfigurationProperties;

import io.arconia.dev.services.api.config.DevServicesProperties;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;

/**
 * Rules about Dev Services.
 */
final class DevServicesRules {

    @ArchTest
    static final ArchRule devServicesDeclareAllCommonProperties = classes()
            .that().implement(DevServicesProperties.class)
            .and().areAnnotatedWith(ConfigurationProperties.class)
            .should(declareAllCommonProperties())
            .because("a common property that a Dev Service doesn't declare can't be configured (ADR 6)");

    private DevServicesRules() {}

    private static ArchCondition<JavaClass> declareAllCommonProperties() {
        return new ArchCondition<>("declare all the common properties") {

            @Override
            public void check(JavaClass type, ConditionEvents events) {
                for (var method : DevServicesProperties.class.getMethods()) {
                    if (type.tryGetMethod(method.getName()).isEmpty()) {
                        events.add(SimpleConditionEvent.violated(type,
                                "%s doesn't declare %s()".formatted(type.getName(), method.getName())));
                    }
                }
            }

        };
    }

}
