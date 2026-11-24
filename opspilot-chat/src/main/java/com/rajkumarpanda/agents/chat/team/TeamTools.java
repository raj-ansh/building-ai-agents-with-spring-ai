package com.rajkumarpanda.agents.chat.team;

import java.util.function.Supplier;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * The specialists as tools, for one request. The customer ID and the
 * notes come from code; the model supplies only the question.
 */
final class TeamTools {

    private final Long customerId;
    private final CaseNotes notes;
    private final OrdersAgent orders;
    private final PolicyAgent policy;
    private final StockAgentClient stock;

    TeamTools(Long customerId, CaseNotes notes, OrdersAgent orders,
            PolicyAgent policy, StockAgentClient stock) {
        this.customerId = customerId;
        this.notes = notes;
        this.orders = orders;
        this.policy = policy;
        this.stock = stock;
    }

    @Tool(name = "askOrdersAgent", description = """
            Ask the orders specialist about this customer's orders:
            items, status, carrier, dates. One clear question.""")
    String askOrdersAgent(@ToolParam(description =
            "The question, with the order ID if there is one")
            String question) {
        return record("orders", question,
                () -> orders.ask(customerId, question, notes));
    }

    @Tool(name = "askPolicyAgent", description = """
            Ask the policy specialist about Kartly's rules: returns,
            refunds, delivery, warranty. One clear question.""")
    String askPolicyAgent(@ToolParam(description = "The question")
            String question) {
        return record("policy", question,
                () -> policy.ask(question, notes));
    }

    @Tool(name = "askStockAgent", description = """
            Ask the warehouse's stock agent whether a product is in
            stock and when the next delivery comes. Name the product.""")
    String askStockAgent(@ToolParam(description = "The question, naming "
            + "the product") String question) {
        // Another team's agent: it gets the question, nothing about the
        // customer.
        return record("stock", question, () -> stock.ask(question));
    }

    private String record(String agent, String question,
            Supplier<String> call) {
        long start = System.nanoTime();
        String answer;
        try {
            answer = call.get();
        } catch (RuntimeException e) {
            answer = "The " + agent + " agent failed: " + e.getMessage();
        }
        notes.add(new CaseNotes.Note(agent, question, answer,
                (System.nanoTime() - start) / 1_000_000));
        return answer;
    }
}
