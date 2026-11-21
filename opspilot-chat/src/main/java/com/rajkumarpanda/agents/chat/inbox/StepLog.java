package com.rajkumarpanda.agents.chat.inbox;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;

import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;

/** Records the steps of one workflow run. Safe for parallel steps. */
public class StepLog {

    private final List<Step> steps = new CopyOnWriteArrayList<>();

    /** Runs one model call and records its time and tokens. */
    public <T> T model(String name, Supplier<T> call,
            Function<T, ChatResponse> response) {
        long start = System.nanoTime();
        T result = call.get();
        Usage usage = response.apply(result).getMetadata().getUsage();
        steps.add(new Step(name, millisSince(start),
                tokens(usage.getPromptTokens()),
                tokens(usage.getCompletionTokens())));
        return result;
    }

    /**
     * Records the time of a step without a token count: plain code, or
     * a service that makes its own model calls (counted elsewhere).
     */
    public <T> T timed(String name, Supplier<T> call) {
        long start = System.nanoTime();
        T result = call.get();
        steps.add(new Step(name, millisSince(start), 0, 0));
        return result;
    }

    /** Input plus output tokens of all model steps so far. */
    public int totalTokens() {
        return steps.stream()
                .mapToInt(s -> s.inputTokens() + s.outputTokens()).sum();
    }

    public List<Step> steps() {
        return List.copyOf(steps);
    }

    private static long millisSince(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }

    private static int tokens(Integer count) {
        return count == null ? 0 : count;
    }
}
