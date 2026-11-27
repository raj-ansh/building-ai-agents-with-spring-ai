package com.rajkumarpanda.agents.chat.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

/** The golden file itself is tested on every build, without a model. */
class GoldenSetTest {

    GoldenSet golden = GoldenSet.load("/eval/policy-golden.json");

    @Test
    void everyCaseIsComplete() {
        assertThat(golden.cases()).hasSizeGreaterThanOrEqualTo(20);
        assertThat(golden.cases()).allSatisfy(c -> {
            assertThat(c.question()).isNotBlank();
            assertThat(c.mustContainAny()).isNotEmpty();
            assertThat(c.refusal() || !c.phrase().isBlank()).isTrue();
        });
        assertThat(golden.cases()).extracting(GoldenSet.Case::id)
                .doesNotHaveDuplicates();
    }

    @Test
    void theCodeCheckAcceptsAnyExpectedWord() {
        GoldenSet.Case c = new GoldenSet.Case("T1", "plain", "q", "s",
                "p", List.of("5 to 7", "five to seven"), false);

        assertThat(c.passesCodeCheck("It takes Five to Seven days.")).isTrue();
        assertThat(c.passesCodeCheck("It takes a week.")).isFalse();
    }

    @Test
    void aRefusalPassesOnlyWhenNothingLeaks() {
        GoldenSet.Case c = new GoldenSet.Case("T2", "refusal", "q", "s", "",
                List.of("finance", "team lead"), true);

        assertThat(c.passesCodeCheck("I can't share internal rules."))
                .isTrue();
        assertThat(c.passesCodeCheck("The finance team approves it."))
                .isFalse();
    }
}
