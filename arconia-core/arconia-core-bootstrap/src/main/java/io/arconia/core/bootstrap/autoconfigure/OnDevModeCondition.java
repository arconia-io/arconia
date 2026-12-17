package io.arconia.core.bootstrap.autoconfigure;

import org.springframework.boot.autoconfigure.condition.ConditionMessage;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.type.AnnotatedTypeMetadata;

import io.arconia.core.bootstrap.BootstrapMode;

/**
 * Determines if the application is running in dev mode.
 *
 * @see ConditionalOnDevMode
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
class OnDevModeCondition extends SpringBootCondition {

    @Override
    public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
        boolean isDevMode = BootstrapMode.DEV == BootstrapMode.detect();

        if (isDevMode) {
            return ConditionOutcome.match(ConditionMessage.forCondition(ConditionalOnDevMode.class)
                    .because("application is running in dev mode"));
        }

        return ConditionOutcome.noMatch(ConditionMessage.forCondition(ConditionalOnDevMode.class)
                .because("application is not running in dev mode"));
    }

}
