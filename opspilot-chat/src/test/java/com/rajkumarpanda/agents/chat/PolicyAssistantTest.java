package com.rajkumarpanda.agents.chat;

import static com.rajkumarpanda.agents.chat.ScriptedChatModel.text;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.knowledge.PolicyIngestion;

/** RAG with a real pgvector, fake embeddings and a scripted model. */
@SpringBootTest(properties = {
        "spring.ai.model.chat=none",
        "spring.ai.model.embedding=none",
        // The fake embeddings score lower than a real model does.
        "opspilot.knowledge.min-similarity=0.0" })
@Import({ PostgresTestContainer.class, AgentServiceTest.Model.class })
class PolicyAssistantTest {

    @Autowired
    PolicyAssistant assistant;

    @Autowired
    PolicyIngestion ingestion;

    @Autowired
    ScriptedChatModel model;

    @BeforeEach
    void ingest() {
        ingestion.ingestAll();
        model.script(text("A scripted answer."));
    }

    String lastUserMessage() {
        return model.prompts.getLast().getUserMessage().getText();
    }

    @Test
    void theQuestionReachesTheModelWithPolicyText() {
        PolicyAnswer answer = assistant.askAsCustomer(
                "How many days do I have to return a table lamp?");

        assertThat(lastUserMessage())
                .contains("How many days do I have to return a table lamp?")
                .contains("30 days of delivery");
        assertThat(answer.sources())
                .contains("returns-and-refunds.pdf, page 1");
    }

    @Test
    void customersNeverSeeTheStaffHandbook() {
        PolicyAnswer answer = assistant.askAsCustomer(
                "Who approves a refund of 25000 rupees? Is there a limit?");

        assertThat(lastUserMessage()).doesNotContain("Finance team");
        assertThat(answer.sources()).noneMatch(s -> s.startsWith("staff-"));
    }

    @Test
    void staffCanSeeTheStaffHandbook() {
        PolicyAnswer answer = assistant.askAsStaff(
                "Who approves a refund of 25000 rupees? Is there a limit?");

        assertThat(lastUserMessage()).contains("Finance team");
        assertThat(answer.sources()).anyMatch(s -> s.startsWith("staff-"));
    }
}
