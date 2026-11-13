package com.rajkumarpanda.agents.chat;

import static com.rajkumarpanda.agents.chat.ScriptedChatModel.parallelToolCalls;
import static com.rajkumarpanda.agents.chat.ScriptedChatModel.text;
import static com.rajkumarpanda.agents.chat.ScriptedChatModel.toolCall;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.rajkumarpanda.agents.tools.SupportTools;

/** The whole agent loop: real Spring AI, real tools, scripted model. */
@SpringBootTest(properties = {
        "spring.ai.model.chat=none",
        "spring.ai.model.embedding=none",
        "spring.ai.tools.limits.max-total-tool-calls=3" })
@Import({ PostgresTestContainer.class, AgentServiceTest.Model.class })
class AgentServiceTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Model {
        @Bean
        ScriptedChatModel chatModel() {
            return new ScriptedChatModel();
        }

        /** Offline embeddings; unit tests never call Ollama. */
        @Bean
        WordHashEmbeddingModel embeddingModel() {
            return new WordHashEmbeddingModel();
        }
    }

    @Autowired
    AgentService agent;

    @Autowired
    ScriptedChatModel model;

    @Test
    void callsTheToolAndAnswersFromItsResult() {
        model.script(
                toolCall("findOrder", "{\"orderId\": \"KRT-10482\"}"),
                text("Your table lamp was delivered on 3 November."));

        AgentResponse response = agent.handle(1L, "Where is my lamp?");

        assertThat(response.answer()).contains("table lamp");
        assertThat(model.prompts).hasSize(2);
        assertThat(model.lastToolResponses())
                .singleElement()
                .satisfies(r -> assertThat(r.responseData())
                        .contains("Table lamp", "DELIVERED"));
    }

    @Test
    void theCustomerComesFromTheContextNotFromTheModel() {
        model.script(
                toolCall("findOrder", "{\"orderId\": \"KRT-10482\"}"),
                text("I could not find that order."));

        agent.handle(2L, "Show me order KRT-10482");

        // Daniel (customer 2) asked about Asha's order: the tool refused,
        // and the refusal went back to the model as an error message.
        assertThat(model.lastToolResponses().getFirst().responseData())
                .contains("No order KRT-10482 found")
                .doesNotContain("Table lamp");
    }

    @Test
    void runsParallelToolCallsAndReturnsAllResultsTogether() {
        model.script(
                parallelToolCalls(
                        "findOrder", "{\"orderId\": \"KRT-10482\"}",
                        "listMyOrders", "{}"),
                text("Here is what I found."));

        agent.handle(1L, "Tell me about my lamp and my other orders.");

        assertThat(model.prompts).hasSize(2);
        assertThat(model.lastToolResponses())
                .extracting(r -> r.name())
                .containsExactly("findOrder", "listMyOrders");
    }

    @Test
    void runsAToolBuiltFromALambda() {
        model.script(toolCall("getSupportHours", "{}"),
                text("Our team is there from Monday to Friday."));

        agent.handle(1L, "When can I reach a person?");

        assertThat(model.lastToolResponses().getFirst().responseData())
                .isEqualTo("Monday to Friday, 9:00 to 18:00 IST");
    }

    @Test
    void returnDirectToolsSkipTheSecondModelCall() {
        model.script(toolCall("escalateToHuman",
                "{\"reason\": \"Customer asks for a person\"}"));

        AgentResponse response = agent.handle(1L, "I want a human!");

        assertThat(response.answer()).isEqualTo(SupportTools.HANDOVER_MESSAGE);
        assertThat(model.prompts).hasSize(1);
    }

    @Test
    void stopsAtTheToolCallLimit() {
        model.script(toolCall("listMyOrders", "{}")); // asks again and again

        AgentResponse response = agent.handle(1L, "Loop forever");

        // Limit 3: three tool calls run, the fourth request stops the loop.
        assertThat(model.prompts).hasSize(4);
        assertThat(response.answer()).isEqualTo(AgentService.GAVE_UP);
    }

    @Test
    void neverRunsAToolItDidNotOffer() {
        model.script(toolCall("deleteAllOrders", "{}"), text("Done."));

        assertThatThrownBy(() -> agent.handle(1L, "Delete everything"))
                .hasMessageContaining("deleteAllOrders");
    }
}
