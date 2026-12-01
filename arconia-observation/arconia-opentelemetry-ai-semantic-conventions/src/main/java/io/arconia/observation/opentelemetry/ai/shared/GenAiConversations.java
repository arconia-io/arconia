package io.arconia.observation.opentelemetry.ai.shared;

import org.jspecify.annotations.Nullable;
import org.springframework.ai.chat.client.advisor.api.MemoryAdvisor;
import org.springframework.ai.chat.client.observation.ChatClientObservationContext;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import io.arconia.core.annotations.Internal;

/**
 * Helpers to identify the conversation a chat client call belongs to.
 */
@Internal
public final class GenAiConversations {

    private GenAiConversations() {}

    /**
     * Returns the conversation id of the chat memory the chat client call belongs to,
     * or null when the call isn't part of a conversation.
     */
    public static @Nullable String conversationId(ChatClientObservationContext context) {
        if (CollectionUtils.isEmpty(context.getRequest().context())) {
            return null;
        }
        var conversationIdValue = context.getRequest().context().get(MemoryAdvisor.CONVERSATION_ID);
        return conversationIdValue instanceof String conversationId && StringUtils.hasText(conversationId)
                ? conversationId : null;
    }

}
