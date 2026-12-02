package io.arconia.observation.opentelemetry.ai.autoconfigure;

import java.util.Map;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.Assert;

import io.arconia.observation.opentelemetry.ai.GenAiConventionFlavor;

/**
 * Condition for {@link ConditionalOnGenAiConventionFlavor}. A value that doesn't bind matches no flavor, and the
 * binding of {@link OpenTelemetryAiConventionsProperties} then reports it.
 */
class OnGenAiConventionFlavorCondition extends SpringBootCondition {

    private static final String FLAVOR_PROPERTY = OpenTelemetryAiConventionsProperties.CONFIG_PREFIX + ".flavor";

    @Override
    public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
        Map<String, @Nullable Object> attributes = metadata.getAnnotationAttributes(ConditionalOnGenAiConventionFlavor.class.getName());
        Assert.state(attributes != null, "Missing @ConditionalOnGenAiConventionFlavor attributes");
        GenAiConventionFlavor required = (GenAiConventionFlavor) attributes.get("value");
        GenAiConventionFlavor configured;
        try {
            configured = Binder.get(context.getEnvironment())
                    .bind(FLAVOR_PROPERTY, GenAiConventionFlavor.class)
                    .orElse(GenAiConventionFlavor.OPENTELEMETRY);
        } catch (BindException ex) {
            return ConditionOutcome.noMatch("'%s' doesn't name a flavor".formatted(FLAVOR_PROPERTY));
        }
        return configured == required
                ? ConditionOutcome.match("'%s' is %s".formatted(FLAVOR_PROPERTY, configured))
                : ConditionOutcome.noMatch("'%s' is %s, not %s".formatted(FLAVOR_PROPERTY, configured, required));
    }

}
