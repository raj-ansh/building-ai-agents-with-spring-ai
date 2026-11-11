package com.rajkumarpanda.agents.memory;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Deletes everything OpsPilot remembers about one customer. */
@Service
public class ForgetMeService {

    private final JdbcClient jdbc;

    public ForgetMeService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public void forget(Long customerId) {
        String owner = ConversationIds.owner(customerId);
        jdbc.sql("""
                DELETE FROM spring_ai_chat_memory
                WHERE conversation_id LIKE :prefix
                """).param("prefix", owner + ":%").update();
        // Session events go with it: the foreign key cascades.
        jdbc.sql("DELETE FROM ai_session WHERE user_id = :owner")
                .param("owner", owner).update();
        jdbc.sql("DELETE FROM customer_preference WHERE customer_id = :id")
                .param("id", customerId).update();
        jdbc.sql("DELETE FROM pending_tool_call WHERE customer_id = :id")
                .param("id", customerId).update();
    }
}
