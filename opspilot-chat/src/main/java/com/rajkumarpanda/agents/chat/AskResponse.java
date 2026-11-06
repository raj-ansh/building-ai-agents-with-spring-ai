package com.rajkumarpanda.agents.chat;

/** The answer, plus which model wrote it and what it cost in tokens. */
public record AskResponse(String answer, String model, Integer inputTokens,
        Integer outputTokens) {
}
