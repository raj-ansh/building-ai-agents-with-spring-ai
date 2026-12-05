package com.rajkumarpanda.agents.chat.rollout;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Chapter 23: which customers talk to the agent. livePercent of them get
 * its answers; the others are handed to staff. With shadow on, the agent
 * also drafts an answer for those, which nobody but staff sees. The salt
 * picks which customers are in the first percent.
 */
@ConfigurationProperties("opspilot.rollout")
public record RolloutProperties(@DefaultValue("100") int livePercent,
        @DefaultValue("false") boolean shadow,
        @DefaultValue("kartly") String salt) {
}
