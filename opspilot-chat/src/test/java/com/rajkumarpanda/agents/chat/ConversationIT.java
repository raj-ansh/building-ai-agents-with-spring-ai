package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.memory.ConversationIds;

/** Memory with a real model on Ollama. Skipped if Ollama is down. */
@SpringBootTest(properties = "spring.ai.model.chat=ollama")
@Import(PostgresTestContainer.class)
class ConversationIT {

    @BeforeAll
    static void ollamaMustBeRunning() {
        assumeTrue(AgentIT.ollamaIsUp(), "Ollama not reachable; skipped");
    }

    @Autowired
    ConversationService conversations;

    @Test
    void remembersWhatTheCustomerSaidEarlier() {
        // Memory always sends the fact; the model does not always use it.
        ModelAttempts.upToThreeTimes(() -> {
            String id = ConversationIds.newConversation();

            conversations.send(1L, id,
                    "I am moving house on 20 November.");
            AgentResponse answer = conversations.send(1L, id,
                    "On which date did I say I am moving house?");

            assertThat(answer.answer()).contains("20");
        });
    }

    @Test
    void aNewConversationStartsEmpty() {
        conversations.send(1L, ConversationIds.newConversation(),
                "I am moving house on 20 November.");
        AgentResponse answer = conversations.send(1L,
                ConversationIds.newConversation(),
                "On which date did I say I am moving house?");

        assertThat(answer.answer()).doesNotContain("20 November");
    }
}
