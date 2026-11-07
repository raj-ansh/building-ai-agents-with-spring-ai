package com.rajkumarpanda.agents.chat;

/** The agent's answer, the model that wrote it, and its token usage. */
public record AgentResponse(String answer, String model, Integer inputTokens,
        Integer outputTokens) {
}
