package com.rajkumarpanda.agents.rawloop;

import tools.jackson.databind.JsonNode;

/**
 * Token counts, as reported in the "usage" field of each response.
 * Input read from the prompt cache is counted (and priced) separately.
 */
public record Usage(long inputTokens, long cacheReadTokens,
        long outputTokens) {

    public static final Usage ZERO = new Usage(0, 0, 0);

    static Usage from(JsonNode response) {
        JsonNode usage = response.path("usage");
        return new Usage(
                usage.path("input_tokens").asLong(0),
                usage.path("cache_read_input_tokens").asLong(0),
                usage.path("output_tokens").asLong(0));
    }

    public Usage plus(Usage other) {
        return new Usage(
                inputTokens + other.inputTokens,
                cacheReadTokens + other.cacheReadTokens,
                outputTokens + other.outputTokens);
    }

    /** Cost in US dollars, given prices per million tokens. */
    public double cost(double inputPrice, double cacheReadPrice,
            double outputPrice) {
        return (inputTokens * inputPrice
                + cacheReadTokens * cacheReadPrice
                + outputTokens * outputPrice) / 1_000_000.0;
    }
}
