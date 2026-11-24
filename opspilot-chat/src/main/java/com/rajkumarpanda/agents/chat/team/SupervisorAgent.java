package com.rajkumarpanda.agents.chat.team;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.model.tool.ToolCallLimitExceededException;
import org.springframework.stereotype.Service;

/**
 * Supervisor design: one agent talks to the customer and delegates to
 * specialists, which it calls as tools. It sees no data itself.
 */
@Service
public class SupervisorAgent {

    static final String SYSTEM = """
            You are the support supervisor of Kartly, an online shop. You
            cannot see orders, policies or stock yourself. Ask your
            specialists with your tools: one question per call, and only
            what you need. Then answer the customer in at most four
            sentences, using only what the specialists said. If they
            could not answer, say so and offer the support team.""";

    private final ChatClient chatClient;
    private final OrdersAgent orders;
    private final PolicyAgent policy;
    private final StockAgentClient stock;

    public SupervisorAgent(ChatClient chatClient, OrdersAgent orders,
            PolicyAgent policy, StockAgentClient stock) {
        this.chatClient = chatClient.mutate().defaultSystem(SYSTEM).build();
        this.orders = orders;
        this.policy = policy;
        this.stock = stock;
    }

    public TeamAnswer handle(Long customerId, String message) {
        CaseNotes notes = new CaseNotes();
        Generation result = chatClient.prompt()
                .user(message)
                .tools(new TeamTools(customerId, notes, orders, policy,
                        stock))
                .call()
                .chatResponse()
                .getResult();
        return new TeamAnswer("supervisor", result.getOutput().getText(),
                notes.notes(), limitReached(result));
    }

    static boolean limitReached(Generation result) {
        return ToolCallLimitExceededException.FINISH_REASON.equals(
                result.getMetadata().getFinishReason());
    }
}
