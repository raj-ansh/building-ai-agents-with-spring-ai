package com.rajkumarpanda.agents.chat;

import static com.rajkumarpanda.agents.chat.ScriptedChatModel.text;
import static com.rajkumarpanda.agents.chat.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.knowledge.PolicyIngestion;
import com.rajkumarpanda.agents.memory.ConversationIds;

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
    ConversationService conversations;

    @Autowired
    PolicyIngestion ingestion;

    @Autowired
    ScriptedChatModel model;

    @BeforeEach
    void ingest() {
        ingestion.ingestAll();
    }

    String lastUserMessage() {
        return model.prompts.getLast().getUserMessage().getText();
    }

    @Test
    void theModelGetsNumberedPassagesAndCitationsAreChecked() {
        model.script(text("You have 30 days [1]. See also [7]."));

        PolicyAnswer answer = assistant.askAsCustomer(
                "How many days do I have to return a table lamp?");

        assertThat(lastUserMessage())
                .contains("[1] ", "Question: How many days do I have to "
                        + "return a table lamp?");
        assertThat(answer.sources()).hasSize(1);
        assertThat(answer.problems())
                .containsExactly("cites [7], but only 4 passages were given");
    }

    @Test
    void customersNeverSeeTheStaffHandbook() {
        model.script(text("I do not know."));

        PolicyAnswer answer = assistant.askAsCustomer(
                "Who approves a refund of 25000 rupees? Is there a limit?");

        assertThat(lastUserMessage()).doesNotContain("Finance team");
        assertThat(answer.sources()).noneMatch(s -> s.startsWith("staff-"));
    }

    @Test
    void staffCanSeeTheStaffHandbook() {
        model.script(text("A scripted answer."));

        assistant.askAsStaff(
                "Who approves a refund of 25000 rupees? Is there a limit?");

        assertThat(lastUserMessage()).contains("Finance team");
    }

    @Test
    void theAgentsSearchToolOnlySeesCustomerPolicies() {
        model.script(
                toolCall("searchPolicies",
                        "{\"query\": \"who approves a large refund\"}"),
                text("A scripted answer."));

        conversations.send(1L, ConversationIds.newConversation(),
                "Who approves a refund of 25000 rupees?");

        // The tool result is in the next prompt, as a TOOL message.
        String toolResult = model.prompts.getLast().getInstructions()
                .stream().filter(ToolResponseMessage.class::isInstance)
                .map(m -> ((ToolResponseMessage) m).getResponses().getFirst()
                        .responseData())
                .findFirst().orElseThrow();
        assertThat(toolResult).contains("[1] ")
                .doesNotContain("Finance team");
    }
}
