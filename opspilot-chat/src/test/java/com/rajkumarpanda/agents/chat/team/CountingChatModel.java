package com.rajkumarpanda.agents.chat.team;

import java.util.concurrent.atomic.AtomicLong;

import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;

/** Counts the calls and tokens of every local model call. */
class CountingChatModel implements ChatModel {

    private final ChatModel delegate;
    private final AtomicLong calls = new AtomicLong();
    private final AtomicLong tokens = new AtomicLong();

    CountingChatModel(ChatModel delegate) {
        this.delegate = delegate;
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        ChatResponse response = delegate.call(prompt);
        calls.incrementAndGet();
        Usage usage = response.getMetadata().getUsage();
        tokens.addAndGet(nz(usage.getPromptTokens())
                + nz(usage.getCompletionTokens()));
        return response;
    }

    // Tool calling looks at the options.
    @Override
    public ChatOptions getOptions() {
        return delegate.getOptions();
    }

    long calls() {
        return calls.get();
    }

    long tokens() {
        return tokens.get();
    }

    void reset() {
        calls.set(0);
        tokens.set(0);
    }

    private static long nz(Integer n) {
        return n == null ? 0 : n;
    }
}
