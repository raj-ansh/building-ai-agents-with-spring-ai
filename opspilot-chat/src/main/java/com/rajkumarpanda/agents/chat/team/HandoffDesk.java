package com.rajkumarpanda.agents.chat.team;

import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.chat.IntentClassifier;
import com.rajkumarpanda.agents.chat.IntentClassifier.Intent;

/**
 * Hand-off design: a cheap classifier picks one specialist, and that
 * specialist answers the customer directly. No supervisor in between.
 */
@Service
public class HandoffDesk {

    private final IntentClassifier classifier;
    private final OrdersAgent orders;
    private final PolicyAgent policy;
    private final StockAgentClient stock;

    public HandoffDesk(IntentClassifier classifier, OrdersAgent orders,
            PolicyAgent policy, StockAgentClient stock) {
        this.classifier = classifier;
        this.orders = orders;
        this.policy = policy;
        this.stock = stock;
    }

    public TeamAnswer handle(Long customerId, String message) {
        CaseNotes notes = new CaseNotes();
        Intent intent = classifier.classify(message);
        TeamTools team = new TeamTools(customerId, notes, orders, policy,
                stock);
        // The owner of the conversation, chosen once, by code.
        String answer = switch (intent) {
            case DELIVERY -> team.askOrdersAgent(message);
            case PRODUCT -> team.askStockAgent(message);
            case REFUND, OTHER -> team.askPolicyAgent(message);
        };
        return new TeamAnswer("handoff to " + notes.notes().getFirst()
                .agent(), answer, notes.notes(), false);
    }
}
