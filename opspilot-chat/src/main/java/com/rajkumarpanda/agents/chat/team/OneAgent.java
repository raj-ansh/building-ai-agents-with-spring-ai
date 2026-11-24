package com.rajkumarpanda.agents.chat.team;

import java.util.Arrays;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.knowledge.PolicySearchTools;
import com.rajkumarpanda.agents.tools.OrderTools;

/**
 * The baseline: one agent with all the tools. Only the stock agent stays
 * a separate agent, because another team owns it.
 */
@Service
public class OneAgent {

    static final String SYSTEM = """
            You are Kartly's support assistant. Use the order tools for
            the customer's orders, searchPolicies for Kartly's rules and
            askStockAgent for stock and deliveries of products. Answer in
            at most four sentences, only with facts from the tools. If
            the tools do not show the answer, say so.""";

    private final ChatClient chatClient;
    private final OrderTools orderTools;
    private final PolicySearchTools policySearch;
    private final OrdersAgent orders;
    private final PolicyAgent policy;
    private final StockAgentClient stock;

    public OneAgent(ChatClient chatClient, OrderTools orderTools,
            PolicySearchTools policySearch, OrdersAgent orders,
            PolicyAgent policy, StockAgentClient stock) {
        this.chatClient = chatClient.mutate().defaultSystem(SYSTEM).build();
        this.orderTools = orderTools;
        this.policySearch = policySearch;
        this.orders = orders;
        this.policy = policy;
        this.stock = stock;
    }

    public TeamAnswer handle(Long customerId, String message) {
        CaseNotes notes = new CaseNotes();
        // Of the team's tools, only the remote stock agent.
        ToolCallback askStock = Arrays.stream(ToolCallbacks.from(
                        new TeamTools(customerId, notes, orders, policy,
                                stock)))
                .filter(t -> t.getToolDefinition().name()
                        .equals("askStockAgent"))
                .findFirst().orElseThrow();
        Generation result = chatClient.prompt()
                .user(message)
                .tools(orderTools, policySearch, askStock)
                .toolContext(Map.of(OrderTools.CUSTOMER_ID, customerId))
                .call()
                .chatResponse()
                .getResult();
        return new TeamAnswer("one-agent", result.getOutput().getText(),
                notes.notes(), SupervisorAgent.limitReached(result));
    }
}
