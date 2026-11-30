package com.rajkumarpanda.agents.chat.observe;

import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Tokens per customer and day. The numbers live in PostgreSQL, so they
 * survive a restart and all instances of the application share them.
 */
public class TokenBudget {

    private final JdbcClient jdbc;
    private final long perDay;

    public TokenBudget(JdbcClient jdbc, BudgetProperties props) {
        this.jdbc = jdbc;
        this.perDay = props.customerTokensPerDay();
    }

    public boolean isSpent(Long customerId) {
        return perDay > 0 && usedToday(customerId) >= perDay;
    }

    public long usedToday(Long customerId) {
        return jdbc.sql("""
                SELECT tokens FROM ai_usage
                WHERE customer_id = :customer AND usage_day = CURRENT_DATE
                """)
                .param("customer", customerId)
                .query(Long.class).optional().orElse(0L);
    }

    public void add(Long customerId, long tokens) {
        jdbc.sql("""
                INSERT INTO ai_usage (customer_id, usage_day, tokens)
                VALUES (:customer, CURRENT_DATE, :tokens)
                ON CONFLICT (customer_id, usage_day)
                DO UPDATE SET tokens = ai_usage.tokens + :tokens
                """)
                .param("customer", customerId)
                .param("tokens", tokens)
                .update();
    }
}
