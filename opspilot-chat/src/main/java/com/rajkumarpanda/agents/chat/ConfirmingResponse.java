package com.rajkumarpanda.agents.chat;

import java.util.List;

/**
 * The answer, every tool the model asked for, and whether the agent has
 * stopped to wait for the customer's confirmation.
 */
public record ConfirmingResponse(String answer, List<String> toolCalls,
        boolean needsConfirmation) {
}
