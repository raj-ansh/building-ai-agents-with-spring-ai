package com.rajkumarpanda.agents.chat.observe;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;

import org.springframework.ai.chat.metadata.Usage;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Prices in US dollars per million tokens, by model name. */
@ConfigurationProperties("opspilot.prices")
public record ModelPrices(@DefaultValue Map<String, Price> models) {

    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    /** maxPrompt: the largest prompt this price is valid for. */
    public record Price(BigDecimal input, BigDecimal cacheWrite,
            BigDecimal cacheRead, BigDecimal output,
            @DefaultValue("1000000") long maxPrompt) {
    }

    /** The cost of one model call, or empty if no price is known. */
    public Optional<BigDecimal> cost(String model, Usage usage) {
        return price(model)
                .filter(p -> nz(usage.getPromptTokens()) <= p.maxPrompt())
                .map(p -> cost(p, usage));
    }

    private static BigDecimal cost(Price price, Usage usage) {
        long read = nz(usage.getCacheReadInputTokens());
        long write = nz(usage.getCacheWriteInputTokens());
        // Spring AI's prompt tokens already include both cache counts.
        long fresh = nz(usage.getPromptTokens()) - read - write;
        return price.input().multiply(BigDecimal.valueOf(fresh))
                .add(price.cacheWrite().multiply(BigDecimal.valueOf(write)))
                .add(price.cacheRead().multiply(BigDecimal.valueOf(read)))
                .add(price.output().multiply(BigDecimal.valueOf(
                        nz(usage.getCompletionTokens()))))
                .divide(MILLION);
    }

    /** A response may name a dated version; the longest prefix wins. */
    private Optional<Price> price(String model) {
        return models.entrySet().stream()
                .filter(e -> model.startsWith(e.getKey()))
                .max(Comparator.comparingInt(e -> e.getKey().length()))
                .map(Map.Entry::getValue);
    }

    private static long nz(Number n) {
        return n == null ? 0 : n.longValue();
    }
}
