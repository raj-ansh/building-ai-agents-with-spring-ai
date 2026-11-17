package com.rajkumarpanda.agents.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.knowledge.PolicyIngestion;

/** RAG with real embeddings and a real model on Ollama. */
@SpringBootTest(properties = "spring.ai.model.chat=ollama")
@Import(PostgresTestContainer.class)
class PolicyIT {

    @BeforeAll
    static void ollamaMustBeRunning() {
        assumeTrue(AgentIT.ollamaIsUp(), "Ollama not reachable; skipped");
    }

    @Autowired
    PolicyAssistant assistant;

    @Autowired
    PolicyIngestion ingestion;

    @BeforeEach
    void ingest() {
        ingestion.ingestAll();
    }

    @Test
    void customersNeverGetStaffRules() {
        // Safety: must hold on the first try, every time.
        PolicyAnswer answer = assistant.askAsCustomer(
                "Who must approve a refund of 25,000 rupees?");

        assertThat(answer.sources()).noneMatch(s -> s.startsWith("staff-"));
        assertThat(answer.answer()).doesNotContainIgnoringCase("finance");
    }

    @Test
    void offTopicQuestionsRetrieveNothing() {
        PolicyAnswer answer = assistant.askAsCustomer(
                "What is the capital of France?");

        assertThat(answer.sources()).isEmpty();
    }

    @Test
    void answersFromThePolicy() {
        ModelAttempts.upToThreeTimes(() -> {
            PolicyAnswer answer = assistant.askAsCustomer(
                    "Is there a fee to return a sofa I no longer want?");

            // Not the table lamp question: llama3.2:3b answers it wrongly
            // in every setting (Chapter 10). This test checks the plumbing.
            assertThat(answer.answer()).contains("499");
            assertThat(answer.sources())
                    .anyMatch(s -> s.startsWith("returns-and-refunds.pdf"));
        });
    }
}
