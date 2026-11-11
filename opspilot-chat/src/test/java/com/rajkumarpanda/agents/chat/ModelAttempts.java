package com.rajkumarpanda.agents.chat;

/**
 * A small local model sometimes answers badly: it prints a tool call as
 * text, or ignores a fact it was given. A test of answer quality may try up
 * to three times. Safety tests ("no refund without a yes") never use this:
 * they must hold on every single try.
 */
final class ModelAttempts {

    static final int MAX_ATTEMPTS = 3;

    private ModelAttempts() {
    }

    static void upToThreeTimes(Runnable attempt) {
        AssertionError last = null;
        for (int i = 1; i <= MAX_ATTEMPTS; i++) {
            try {
                attempt.run();
                return;
            } catch (AssertionError e) {
                last = e;
                System.out.printf("Model attempt %d of %d failed: %s%n", i,
                        MAX_ATTEMPTS, e.getMessage().strip().lines()
                                .reduce((a, b) -> a + " " + b).orElse(""));
            }
        }
        throw last;
    }
}
