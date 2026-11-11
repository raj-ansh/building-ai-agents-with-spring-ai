package com.rajkumarpanda.agents.memory;

import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.session.advisor.SessionMemoryAdvisor;

/**
 * The server builds every memory ID from the signed-in customer. A client
 * only names one of its own conversations, so it cannot reach another's.
 */
public final class ConversationIds {

    private static final Pattern CLIENT_ID =
            Pattern.compile("[0-9a-fA-F-]{36}");

    private ConversationIds() {
    }

    public static String newConversation() {
        return UUID.randomUUID().toString();
    }

    public static String memoryId(Long customerId, String conversationId) {
        if (!CLIENT_ID.matcher(conversationId).matches()) {
            throw new IllegalArgumentException("Bad conversation ID");
        }
        return owner(customerId) + ":" + conversationId;
    }

    public static String owner(Long customerId) {
        return "customer-" + customerId;
    }

    /** What both memory advisors read from the request. */
    public static Map<String, Object> advisorParams(Long customerId,
            String conversationId) {
        return Map.of(
                ChatMemory.CONVERSATION_ID,
                memoryId(customerId, conversationId),
                SessionMemoryAdvisor.USER_ID_CONTEXT_KEY,
                owner(customerId));
    }
}
