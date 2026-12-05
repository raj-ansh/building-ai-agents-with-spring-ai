package com.rajkumarpanda.agents.chat.rollout;

import org.springframework.stereotype.Component;

/**
 * Puts each customer into one of 100 buckets, always the same one. When
 * the live percentage grows from 5 to 20, the first 5% stay live: nobody
 * loses the agent they already had.
 */
@Component
public class RolloutGate {

    private final RolloutProperties props;

    public RolloutGate(RolloutProperties props) {
        this.props = props;
    }

    public boolean isLive(Long customerId) {
        return bucket(customerId) < props.livePercent();
    }

    public boolean shadow() {
        return props.shadow();
    }

    int bucket(Long customerId) {
        return Math.floorMod((props.salt() + ":" + customerId).hashCode(),
                100);
    }
}
