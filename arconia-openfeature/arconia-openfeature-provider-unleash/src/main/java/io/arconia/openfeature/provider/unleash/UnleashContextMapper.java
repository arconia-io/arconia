package io.arconia.openfeature.provider.unleash;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

import dev.openfeature.sdk.EvaluationContext;
import dev.openfeature.sdk.Value;

import io.getunleash.engine.Context;

import org.jspecify.annotations.Nullable;
import org.springframework.util.StringUtils;

/**
 * Turns an OpenFeature evaluation context into an Unleash context.
 * <p>
 * The targeting key is the Unleash user id. The attributes named after an Unleash context
 * field are that field, and any other attribute with a simple value is a context property,
 * as text. Attributes holding a list or a structure are left out, since Unleash has no
 * place for them.
 */
final class UnleashContextMapper {

    private static final String APP_NAME = "appName";

    private static final String ENVIRONMENT = "environment";

    private static final String SESSION_ID = "sessionId";

    private static final String REMOTE_ADDRESS = "remoteAddress";

    private static final String CURRENT_TIME = "currentTime";

    private final String appName;

    @Nullable
    private final String environment;

    private final Clock clock;

    UnleashContextMapper(String appName, @Nullable String environment, Clock clock) {
        this.appName = appName;
        this.environment = environment;
        this.clock = clock;
    }

    Context map(EvaluationContext evaluationContext) {
        Context context = new Context();
        context.setAppName(appName);
        context.setEnvironment(environment);

        Map<String, String> properties = new LinkedHashMap<>();
        evaluationContext.asMap().forEach((name, value) -> {
            String text = text(value);
            if (text == null || EvaluationContext.TARGETING_KEY.equals(name)) {
                return;
            }
            switch (name) {
                case APP_NAME -> context.setAppName(text);
                case ENVIRONMENT -> context.setEnvironment(text);
                case SESSION_ID -> context.setSessionId(text);
                case REMOTE_ADDRESS -> context.setRemoteAddress(text);
                case CURRENT_TIME -> context.setCurrentTime(text);
                default -> properties.put(name, text);
            }
        });
        context.setProperties(properties);

        if (StringUtils.hasText(evaluationContext.getTargetingKey())) {
            context.setUserId(evaluationContext.getTargetingKey());
        }
        if (context.getCurrentTime() == null) {
            // An instant is always written with its seconds, which the engine needs to read it.
            context.setCurrentTime(clock.instant().toString());
        }
        return context;
    }

    @Nullable
    private static String text(@Nullable Value value) {
        if (value == null || value.isNull() || value.isList() || value.isStructure()) {
            return null;
        }
        return String.valueOf(value.asObject());
    }

}
