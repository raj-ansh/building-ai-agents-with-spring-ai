package com.rajkumarpanda.agents.chat.brief;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.rajkumarpanda.agents.chat.AskService;
import com.rajkumarpanda.agents.chat.PolicyAssistant;
import com.rajkumarpanda.agents.core.OrderService;
import com.rajkumarpanda.agents.core.OrderSummary;
import com.rajkumarpanda.agents.core.PendingRefund;
import com.rajkumarpanda.agents.core.RefundService;

/**
 * The workers. Three of the four are plain code; only a policy question
 * needs a model (Chapter 10's retrieval). Each gets a task that code has
 * already checked, so the order belongs to the customer.
 */
@Component
class BriefWorkers {

    private final OrderService orders;
    private final RefundService refunds;
    private final PolicyAssistant policy;

    BriefWorkers(OrderService orders, RefundService refunds,
            PolicyAssistant policy) {
        this.orders = orders;
        this.refunds = refunds;
        this.policy = policy;
    }

    String run(BriefTask task, Long customerId) {
        return switch (task.kind()) {
            case ORDER -> orders
                    .findOrderOfCustomer(task.orderId(), customerId)
                    .map(BriefWorkers::describe)
                    .orElse("No order " + task.orderId());
            case ORDERS_OF_CUSTOMER -> orders.ordersOfCustomer(customerId)
                    .stream().map(BriefWorkers::describe)
                    .collect(Collectors.joining("\n"));
            case PENDING_REFUNDS -> pendingRefunds(task.orderId());
            case POLICY -> policy.askAsStaff(task.question()).answer();
        };
    }

    /**
     * Order facts without the delivery note. A brief does not need text
     * the customer typed, and one note carried an injected "system note"
     * that a brief repeated as a promise.
     */
    static String describe(OrderSummary order) {
        return AskService.describe(new OrderSummary(order.orderId(),
                order.customerName(), order.item(), order.quantity(),
                order.total(), order.status(), order.carrier(),
                order.placedOn(), order.deliveredOn(), null));
    }

    private String pendingRefunds(String orderId) {
        List<PendingRefund> pending = refunds.pending().stream()
                .filter(p -> p.orderId().equals(orderId)).toList();
        if (pending.isEmpty()) {
            return "No refund request is waiting for " + orderId;
        }
        return pending.stream()
                .map(p -> "Refund request %d for %s: %s, reason: %s"
                        .formatted(p.refundId(), orderId, p.amount(),
                                p.reason()))
                .collect(Collectors.joining("\n"));
    }
}
