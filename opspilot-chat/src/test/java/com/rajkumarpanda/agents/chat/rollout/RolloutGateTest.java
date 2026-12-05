package com.rajkumarpanda.agents.chat.rollout;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import org.junit.jupiter.api.Test;

/** Which customers are live, for 10,000 customer IDs. */
class RolloutGateTest {

    static Set<Long> live(int percent) {
        RolloutGate gate = new RolloutGate(
                new RolloutProperties(percent, false, "kartly"));
        return LongStream.rangeClosed(1, 10_000).boxed()
                .filter(gate::isLive).collect(Collectors.toSet());
    }

    @Test
    void zeroAndHundredMeanNobodyAndEverybody() {
        assertThat(live(0)).isEmpty();
        assertThat(live(100)).hasSize(10_000);
    }

    @Test
    void fivePercentIsAboutFivePercent() {
        int live = live(5).size();
        System.out.println("5% live: " + live + " of 10,000");
        assertThat(live).isBetween(400, 600);
    }

    @Test
    void growingTheShareKeepsTheCustomersWhoWereLive() {
        assertThat(live(20)).containsAll(live(5));
    }

    @Test
    void aCustomerStaysInTheSameBucket() {
        RolloutGate gate = new RolloutGate(
                new RolloutProperties(50, false, "kartly"));
        assertThat(gate.bucket(42L)).isEqualTo(gate.bucket(42L));
    }
}
