package com.rajkumarpanda.agents.chat;

import java.util.List;
import java.util.UUID;

/**
 * The answer, every tool the model asked for, and whether the agent has
 * stopped to wait for the customer's confirmation. If it has, send
 * pendingCallId back to confirm.
 */
public record ConfirmingResponse(String answer, List<String> toolCalls,
        boolean needsConfirmation, UUID pendingCallId) {
}
