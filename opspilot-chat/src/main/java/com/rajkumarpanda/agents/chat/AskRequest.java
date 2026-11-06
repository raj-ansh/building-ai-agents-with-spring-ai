package com.rajkumarpanda.agents.chat;

/**
 * A customer question, optionally about one order.
 * {@code brief} is a Boolean, not a boolean: Jackson 3 rejects a missing
 * JSON field for a primitive type.
 */
public record AskRequest(String question, String orderId, Boolean brief) {

    public boolean isBrief() {
        return Boolean.TRUE.equals(brief);
    }
}
