package com.rajkumarpanda.agents.chat;

/**
 * The answer, which model wrote it, what it cost in tokens, and which
 * prompt version produced it (so you can trace answers to prompts).
 */
public record AskResponse(String answer, String model, Integer inputTokens,
        Integer outputTokens, String promptVersion) {
}
