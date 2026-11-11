package com.rajkumarpanda.agents.memory;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;

import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Memory never expires by itself, so OpsPilot deletes idle chats. */
@Component
public class ConversationRetention {

    private final JdbcClient jdbc;
    private final SessionService sessions;
    private final Duration keepFor;

    public ConversationRetention(JdbcClient jdbc, SessionService sessions,
            @Value("${opspilot.memory.keep-for:30d}") Duration keepFor) {
        this.jdbc = jdbc;
        this.sessions = sessions;
        this.keepFor = keepFor;
    }

    @Scheduled(cron = "0 0 3 * * *")
    public void deleteIdleConversations() {
        jdbc.sql("""
                DELETE FROM spring_ai_chat_memory
                WHERE conversation_id IN (
                    SELECT conversation_id FROM spring_ai_chat_memory
                    GROUP BY conversation_id
                    HAVING max("timestamp") < :cutoff)
                """)
                .param("cutoff", Timestamp.from(Instant.now().minus(keepFor)))
                .update();
        // The session store sets an expiry time but never deletes itself.
        sessions.deleteExpiredSessions(Instant.now());
    }
}
