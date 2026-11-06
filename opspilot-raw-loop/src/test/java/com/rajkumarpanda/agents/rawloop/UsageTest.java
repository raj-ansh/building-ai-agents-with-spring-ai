package com.rajkumarpanda.agents.rawloop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class UsageTest {

    @Test
    void readsCacheReadsSeparately() {
        var response = JsonMapper.builder().build().readTree("""
                {"usage": {"input_tokens": 73,
                           "cache_read_input_tokens": 95,
                           "output_tokens": 28}}
                """);
        assertThat(Usage.from(response)).isEqualTo(new Usage(73, 95, 28));
    }

    @Test
    void costUsesThreePrices() {
        // 15,000 input + 1,000 output on Sonnet 5.5 = $0.04 (Chapter 2)
        Usage usage = new Usage(15_000, 0, 1_000);
        assertThat(usage.cost(2.00, 0.10, 10.00)).isCloseTo(0.04,
                within(1e-9));
    }
}
