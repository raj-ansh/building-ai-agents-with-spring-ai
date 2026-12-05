package com.rajkumarpanda.agents.chat.rollout;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.rajkumarpanda.agents.chat.AgentResponse;

/** Messages handed to staff, with the agent's draft if there is one. */
@Repository
public class HandoverLog {

    /** One message, as staff see it. */
    public record Handover(long id, long customerId, String message,
            String draft, String wantedTools, Boolean fitToSend) {
    }

    /** How many drafts staff reviewed, and how many they would send. */
    public record Summary(long reviewed, long fitToSend) {
    }

    private final JdbcClient jdbc;

    public HandoverLog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long open(Long customerId, String message) {
        return jdbc.sql("""
                INSERT INTO handover (customer_id, message)
                VALUES (:customer, :message) RETURNING id
                """)
                .param("customer", customerId)
                .param("message", message)
                .query(Long.class).single();
    }

    public void draft(long id, AgentResponse draft, List<String> wanted) {
        jdbc.sql("""
                UPDATE handover SET draft = :draft, model = :model,
                       wanted_tools = :wanted
                WHERE id = :id
                """)
                .param("draft", draft.answer())
                .param("model", draft.model())
                .param("wanted", String.join("\n", wanted))
                .param("id", id)
                .update();
    }

    public List<Handover> waiting() {
        return jdbc.sql("""
                SELECT id, customer_id, message, draft, wanted_tools,
                       fit_to_send
                FROM handover WHERE fit_to_send IS NULL ORDER BY id
                """)
                .query(Handover.class).list();
    }

    public boolean review(long id, boolean fitToSend) {
        return jdbc.sql("""
                UPDATE handover SET fit_to_send = :fit
                WHERE id = :id AND draft IS NOT NULL
                """)
                .param("fit", fitToSend)
                .param("id", id)
                .update() == 1;
    }

    public Summary summary() {
        return jdbc.sql("""
                SELECT count(fit_to_send), count(*) FILTER (WHERE fit_to_send)
                FROM handover
                """)
                .query((rs, row) -> new Summary(rs.getLong(1),
                        rs.getLong(2)))
                .single();
    }
}
