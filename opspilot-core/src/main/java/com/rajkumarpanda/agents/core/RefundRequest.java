package com.rajkumarpanda.agents.core;

import java.math.BigDecimal;

/** The outcome of asking for a refund, written for the agent to relay. */
public record RefundRequest(Outcome outcome, Long refundId,
        BigDecimal amount, String message) {

    public enum Outcome {
        /** A new request now waits for a staff decision. */
        CREATED,
        /** This order already has an open refund; nothing new happened. */
        ALREADY_OPEN,
        /** The rules do not allow a refund for this order. */
        NOT_ELIGIBLE
    }
}
