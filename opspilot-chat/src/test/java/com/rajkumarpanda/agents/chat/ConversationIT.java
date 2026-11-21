package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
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

    @Autowired
    ChatMemory chatMemory;

    @Test
    void remembersWhatTheCustomerSaidEarlier() {
        String id = ConversationIds.newConversation();

        conversations.send(1L, id, "I am moving house on 20 November.");
        AgentResponse answer = conversations.send(1L, id,
                "On which date did I say I am moving house?");

        // Memory keeps the fact and sends it with the second turn. Whether
        // the model uses it varies: in full test runs llama3.2:3b often
        // called findOrder("20 November") instead of answering (Chapter 13).
        assertThat(chatMemory.get(ConversationIds.memoryId(1L, id)))
                .extracting(Message::getText)
                .anyMatch(text -> text != null
                        && text.contains("20 November"));
        System.out.println("Model answer: " + answer.answer());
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
