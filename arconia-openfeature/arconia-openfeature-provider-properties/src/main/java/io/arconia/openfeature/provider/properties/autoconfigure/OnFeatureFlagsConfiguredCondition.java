package io.arconia.openfeature.provider.properties.autoconfigure;

import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionMessage;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Determines if any feature flag is defined in the configuration of the application.
 */
class OnFeatureFlagsConfiguredCondition extends SpringBootCondition {

    private static final String FLAGS_PROPERTY = FeatureFlagsProperties.CONFIG_PREFIX + ".flags";

    private static final Bindable<Map<String, Object>> FLAGS = Bindable.mapOf(String.class, Object.class);

    @Override
    public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
        ConditionMessage.Builder message = ConditionMessage.forCondition("Feature Flags Configured Condition");
        Map<String, Object> flags = Binder.get(context.getEnvironment()).bind(FLAGS_PROPERTY, FLAGS).orElse(Map.of());
        if (!flags.isEmpty()) {
            return ConditionOutcome.match(message.foundExactly("configured feature flags"));
        }
        return ConditionOutcome.noMatch(message.notAvailable("configured feature flags"));
    }

}
