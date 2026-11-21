package com.rajkumarpanda.agents.chat.inbox;

import java.util.List;

import com.rajkumarpanda.agents.chat.IntentClassifier.Intent;

/**
 * What the inbox workflow decided for one message, and why.
 *
 * @param route    what happens next
 * @param reply    the reply to send, or a draft for staff; may be null
 * @param reasons  why the message went to staff; empty when sent
 * @param intent   what the routing step read in the message
 * @param steps    every step, with its time and tokens
 */
public record InboxResult(Route route, String reply, List<String> reasons,
        Intent intent, List<Step> steps) {

    public enum Route {
        /** The reply passed every check and can be sent. */
        SEND_REPLY,
        /** A fixed reply asks the customer for their order ID. */
        ASK_FOR_ORDER_ID,
        /** A person handles it, with the draft if there is one. */
        STAFF
    }

    public int totalTokens() {
        return steps.stream()
                .mapToInt(s -> s.inputTokens() + s.outputTokens()).sum();
    }
}
