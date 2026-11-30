package com.rajkumarpanda.agents.chat;

import static com.rajkumarpanda.agents.chat.ScriptedChatModel.text;
import static com.rajkumarpanda.agents.chat.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.rajkumarpanda.agents.chat.observe.BudgetAdvisor;
import com.rajkumarpanda.agents.chat.observe.TokenBudget;
import com.rajkumarpanda.agents.memory.ConversationIds;

/** The daily budget. Every scripted model call uses 220 tokens. */
@SpringBootTest(properties = { "spring.ai.model.chat=none",
        "spring.ai.model.embedding=none",
        "opspilot.budget.customer-tokens-per-day=400",
        "management.otlp.metrics.export.enabled=false",
        "management.tracing.export.enabled=false" })
@Import({ PostgresTestContainer.class, AgentServiceTest.Model.class })
class BudgetTest {

    @Autowired
    ConversationService conversations;

    @Autowired
    AgentService agent;

    @Autowired
    ScriptedChatModel model;

    @Autowired
    TokenBudget budget;

    @Autowired
    JdbcClient jdbc;

    @BeforeEach
    void newDay() {
        jdbc.sql("DELETE FROM ai_usage").update();
    }

    String send(long customer, String message) {
        return conversations.send(customer,
                ConversationIds.newConversation(), message).answer();
    }

    @Test
    void theTokensOfATurnAreCounted() {
        model.script(
                toolCall("findOrder", "{\"orderId\": \"KRT-10482\"}"),
                text("It was delivered."));

        send(1L, "Where is my lamp?");

        assertThat(budget.usedToday(1L)).isEqualTo(440);
        assertThat(budget.usedToday(2L)).isZero();
    }

    @Test
    void aSpentBudgetMeansNoModelCall() {
        budget.add(1L, 400);
        model.script(text("Hello."));

        assertThat(send(1L, "Hi")).isEqualTo(BudgetAdvisor.SPENT);
        assertThat(model.prompts).isEmpty();
        // The other customers are not affected.
        assertThat(send(2L, "Hi")).isEqualTo("Hello.");
    }

    @Test
    void aTurnIsStoppedBetweenTwoSteps() {
        budget.add(1L, 200);
        model.script(
                toolCall("findOrder", "{\"orderId\": \"KRT-10482\"}"),
                text("It was delivered."));

        // 200 + 220 is over 400 after the first of the two calls.
        assertThat(send(1L, "Where is my lamp?"))
                .isEqualTo(BudgetAdvisor.SPENT);
        assertThat(model.prompts).hasSize(1);
        assertThat(budget.usedToday(1L)).isEqualTo(420);
    }

    @Test
    void theOtherAgentSharesTheBudget() {
        budget.add(1L, 400);
        model.script(text("Hello."));

        assertThat(agent.handle(1L, "Hi").answer())
                .isEqualTo(BudgetAdvisor.SPENT);
    }

    @Test
    void streamsAreCountedAndStoppedToo() {
        model.script(
                toolCall("findOrder", "{\"orderId\": \"KRT-10482\"}"),
                text("It was delivered."));
        assertThat(stream()).isEqualTo("It was delivered.");
        assertThat(budget.usedToday(1L)).isEqualTo(440);

        assertThat(stream()).isEqualTo(BudgetAdvisor.SPENT);
    }

    private String stream() {
        return conversations.stream(1L, ConversationIds.newConversation(),
                        "Where is my lamp?", tool -> { })
                .toStream()
                .map(r -> r.getResult().getOutput().getText())
                .collect(Collectors.joining());
    }
}
