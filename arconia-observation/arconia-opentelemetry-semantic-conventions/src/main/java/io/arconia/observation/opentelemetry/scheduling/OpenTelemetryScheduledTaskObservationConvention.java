package io.arconia.observation.opentelemetry.scheduling;

import java.util.List;
import java.util.Set;

import io.micrometer.common.KeyValue;
import io.micrometer.common.KeyValues;
import io.micrometer.observation.GlobalObservationConvention;
import io.micrometer.observation.Observation;
import io.opentelemetry.semconv.CodeAttributes;

import org.springframework.scheduling.support.DefaultScheduledTaskObservationConvention;
import org.springframework.scheduling.support.ScheduledTaskObservationContext;
import org.springframework.scheduling.support.ScheduledTaskObservationDocumentation;

import io.arconia.core.annotations.Incubating;

/**
 * Convention for the observations of scheduled tasks, recording the stable {@code code.function.name}
 * attribute of the OpenTelemetry Semantic Conventions in place of the {@code code.function} and
 * {@code code.namespace} attributes of Spring Framework. Spring Framework doesn't follow the OpenTelemetry
 * Semantic Conventions for scheduled tasks, but its attribute names are the ones those conventions have since
 * deprecated in favor of {@code code.function.name}, which holds the same information. The other attributes
 * of Spring Framework are kept, including the ones later versions add.
 * <p>
 * Spring Framework doesn't let applications set the convention of scheduled tasks: {@code ScheduledMethodRunnable}
 * always uses its default one, so it's registered as a global convention, which observations without a convention
 * of their own use. Supporting a custom convention was requested and declined, with a global convention extending
 * {@link DefaultScheduledTaskObservationConvention} as the way to customize these observations.
 * <p>
 * An OpenTelemetry variant of the convention in Spring Framework, which Spring Boot could apply
 * when {@code management.observations.conventions} is {@code open-telemetry}, would replace this one.
 *
 * @see <a href="https://opentelemetry.io/docs/specs/semconv/registry/attributes/code/">OpenTelemetry Semantic Conventions for code attributes</a>
 * @see <a href="https://github.com/spring-projects/spring-framework/issues/32563">spring-framework#32563</a>
 * @see <a href="https://github.com/spring-projects/spring-framework/issues/37807">spring-framework#37807</a>
 */
@Incubating
public final class OpenTelemetryScheduledTaskObservationConvention extends DefaultScheduledTaskObservationConvention
        implements GlobalObservationConvention<ScheduledTaskObservationContext> {

    private static final Set<String> REPLACED_KEYS = Set.of(
            ScheduledTaskObservationDocumentation.LowCardinalityKeyNames.CODE_FUNCTION.asString(),
            ScheduledTaskObservationDocumentation.LowCardinalityKeyNames.CODE_NAMESPACE.asString());

    @Override
    public KeyValues getLowCardinalityKeyValues(ScheduledTaskObservationContext context) {
        List<KeyValue> keyValues = super.getLowCardinalityKeyValues(context).stream()
                .filter(keyValue -> !REPLACED_KEYS.contains(keyValue.getKey()))
                .toList();
        return KeyValues.of(keyValues).and(codeFunctionName(context));
    }

    /**
     * Returns the fully qualified name of the scheduled method, written as in the stack traces of the JVM,
     * such as {@code com.example.Jobs$Cleanup.run} for a nested class.
     */
    private static KeyValue codeFunctionName(ScheduledTaskObservationContext context) {
        return KeyValue.of(CodeAttributes.CODE_FUNCTION_NAME.getKey(),
                context.getTargetClass().getName() + "." + context.getMethod().getName());
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof ScheduledTaskObservationContext;
    }

}
