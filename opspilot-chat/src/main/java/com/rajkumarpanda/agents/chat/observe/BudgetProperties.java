package com.rajkumarpanda.agents.chat.observe;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Daily token budget of one customer. 0 switches the limit off. */
@ConfigurationProperties("opspilot.budget")
public record BudgetProperties(long customerTokensPerDay) {
}
