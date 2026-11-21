package com.rajkumarpanda.agents.chat.brief;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/** One task in the orchestrator's plan, for one worker. */
public record BriefTask(
        @JsonPropertyDescription("ORDER: facts about one order. "
                + "ORDERS_OF_CUSTOMER: all orders of this customer. "
                + "PENDING_REFUNDS: refund requests waiting for staff, for "
                + "one order. POLICY: a question about Kartly's policies.")
        Kind kind,

        @JsonProperty(required = false)
        @JsonPropertyDescription("For ORDER and PENDING_REFUNDS: an order ID "
                + "written in the request. Leave out otherwise.")
        String orderId,

        @JsonProperty(required = false)
        @JsonPropertyDescription("For POLICY: the question to look up. "
                + "Leave out otherwise.")
        String question,

        @JsonPropertyDescription("Why the brief needs this, in a few words")
        String reason) {

    public enum Kind { ORDER, ORDERS_OF_CUSTOMER, PENDING_REFUNDS, POLICY }
}
