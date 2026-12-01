package io.arconia.observation.opentelemetry.ai.openllmetry;

import io.micrometer.common.KeyValue;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationView;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.advisor.observation.AdvisorObservationContext;
import org.springframework.ai.chat.client.observation.ChatClientObservationContext;
import org.springframework.ai.model.observation.ModelObservationContext;
import org.springframework.ai.tool.observation.ToolCallingObservationContext;

import io.arconia.core.annotations.Internal;

/**
 * Observation handler that records the Traceloop workflow name on the model, tool, and advisor spans nested in a
 * chat client call, as the OpenLLMetry SDK does for every span started within a workflow. Traceloop reads it to
 * attribute each span to its workflow.
 */
@Internal
public final class OpenLLMetryWorkflowNameObservationHandler implements ObservationHandler<Observation.Context> {

    @Override
    public void onStart(Observation.Context context) {
        if (isInChatClientCall(context.getParentObservation())) {
            context.addHighCardinalityKeyValue(KeyValue.of(OpenLLMetryAttributes.TRACELOOP_WORKFLOW_NAME,
                    OpenLLMetryChatClientObservationConvention.WORKFLOW_NAME));
        }
    }

    @Override
    public boolean supportsContext(Observation.Context context) {
        return context instanceof ModelObservationContext<?, ?>
                || context instanceof ToolCallingObservationContext
                || context instanceof AdvisorObservationContext;
    }

    /**
     * Walks up the observations enclosing the current one, looking for a chat client call.
     */
    private static boolean isInChatClientCall(@Nullable ObservationView parent) {
        while (parent != null) {
            if (parent.getContextView() instanceof ChatClientObservationContext) {
                return true;
            }
            parent = parent.getContextView().getParentObservation();
        }
        return false;
    }

}
