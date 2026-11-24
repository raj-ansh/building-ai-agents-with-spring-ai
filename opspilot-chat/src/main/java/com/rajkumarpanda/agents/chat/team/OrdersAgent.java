package com.rajkumarpanda.agents.chat.team;

import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.tools.OrderTools;

/** A specialist: knows one customer's orders, and nothing else. */
@Component
public class OrdersAgent {

    static final String SYSTEM = """
            You are Kartly's orders specialist. Answer only with facts
            from your order tools: order IDs, items, status, carrier and
            dates. Use two or three sentences. If the tools do not show
            the answer, say so. Never promise a refund or a date.""";

    private final ChatClient chatClient;
    private final OrderTools orderTools;

    public OrdersAgent(ChatClient chatClient, OrderTools orderTools) {
        this.chatClient = chatClient.mutate().defaultSystem(SYSTEM).build();
        this.orderTools = orderTools;
    }

    public String ask(Long customerId, String question, CaseNotes notes) {
        return chatClient.prompt()
                .user(notes.withFacts(question))
                .tools(orderTools)
                .toolContext(Map.of(OrderTools.CUSTOMER_ID, customerId))
                .call()
                .content();
    }
}
