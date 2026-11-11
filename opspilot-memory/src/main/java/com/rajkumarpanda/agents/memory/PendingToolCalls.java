package com.rajkumarpanda.agents.memory;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/** Tool calls that wait for a yes. Single use, and they expire. */
@Service
public class PendingToolCalls {

    static final Duration TIME_TO_CONFIRM = Duration.ofMinutes(15);

    public record PendingCall(String toolName, String arguments) {
    }

    private final JdbcClient jdbc;

    public PendingToolCalls(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public UUID save(Long customerId, String toolName, String arguments) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO pending_tool_call
                    (id, customer_id, tool_name, arguments, expires_at)
                VALUES (:id, :customer, :tool, :arguments, :expires)
                """)
                .param("id", id)
                .param("customer", customerId)
                .param("tool", toolName)
                .param("arguments", arguments)
                .param("expires", OffsetDateTime.now().plus(TIME_TO_CONFIRM))
                .update();
        return id;
    }

    /** One statement: two clicks on "yes" cannot both get the call. */
    public Optional<PendingCall> take(Long customerId, UUID id) {
        return jdbc.sql("""
                DELETE FROM pending_tool_call
                WHERE id = :id AND customer_id = :customer
                  AND expires_at > now()
                RETURNING tool_name, arguments
                """)
                .param("id", id)
                .param("customer", customerId)
                .query((rs, row) -> new PendingCall(
                        rs.getString("tool_name"),
                        rs.getString("arguments")))
                .optional();
    }
}
