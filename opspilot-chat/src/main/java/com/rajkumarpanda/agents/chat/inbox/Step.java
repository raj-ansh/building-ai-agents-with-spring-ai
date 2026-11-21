package com.rajkumarpanda.agents.chat.inbox;

/** One step of a workflow run: how long it took and what it cost. */
public record Step(String name, long millis, int inputTokens,
        int outputTokens) {
}
