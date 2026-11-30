package com.rajkumarpanda.agents.chat.observe;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.Usage;

class ModelPricesTest {

    static final ModelPrices PRICES = new ModelPrices(Map.of(
            "claude-sonnet-5-5", price("2", "2.50", "0.10", "10", 1_000_000),
            "claude-haiku-5-5", price("0.10", "0.125", "0.01", "0.50",
                    100_000)));

    static ModelPrices.Price price(String input, String write, String read,
            String output, long maxPrompt) {
        return new ModelPrices.Price(new BigDecimal(input),
                new BigDecimal(write), new BigDecimal(read),
                new BigDecimal(output), maxPrompt);
    }

    static Usage usage(int prompt, int output, long read, long write) {
        return new DefaultUsage(prompt, output, prompt + output, null, read,
                write);
    }

    @Test
    void withoutACacheItIsInputPlusOutput() {
        // The five-step request of Chapter 2: $0.030 + $0.010.
        assertThat(PRICES.cost("claude-sonnet-5-5",
                usage(15_000, 1_000, 0, 0)).orElseThrow())
                .isEqualByComparingTo("0.04");
    }

    @Test
    void cachedTokensAreNotChargedTwice() {
        // 15,000 prompt tokens, of which 12,000 were read from the cache.
        assertThat(PRICES.cost("claude-sonnet-5-5",
                usage(15_000, 1_000, 12_000, 0)).orElseThrow())
                .isEqualByComparingTo("0.0172");
    }

    /**
     * Chapter 1's five-step task: 2,000 tokens of system prompt and tools
     * in every call, and 0, 500, ... 2,000 tokens of conversation.
     */
    static BigDecimal fiveSteps(boolean cached, boolean warm) {
        BigDecimal total = BigDecimal.ZERO;
        for (int step = 0; step < 5; step++) {
            boolean read = cached && (warm || step > 0);
            boolean write = cached && !read;
            total = total.add(PRICES.cost("claude-sonnet-5-5",
                    usage(2_000 + 500 * step, 200, read ? 2_000 : 0,
                            write ? 2_000 : 0)).orElseThrow());
        }
        return total;
    }

    @Test
    void whatCachingSavesInAFiveStepTask() {
        assertThat(fiveSteps(false, false)).isEqualByComparingTo("0.04");
        assertThat(fiveSteps(true, false)).isEqualByComparingTo("0.0258");
        assertThat(fiveSteps(true, true)).isEqualByComparingTo("0.021");
    }

    @Test
    void aDatedModelNameFindsItsPrice() {
        assertThat(PRICES.cost("claude-sonnet-5-5-20260901",
                usage(1_000, 0, 0, 0))).isPresent();
    }

    @Test
    void anUnknownModelHasNoPrice() {
        assertThat(PRICES.cost("llama3.2:3b", usage(1_000, 10, 0, 0)))
                .isEmpty();
    }

    @Test
    void aPromptBeyondThePriceListHasNoPrice() {
        assertThat(PRICES.cost("claude-haiku-5-5",
                usage(100_001, 10, 0, 0))).isEmpty();
    }
}
