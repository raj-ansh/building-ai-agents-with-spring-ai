package com.rajkumarpanda.agents.core;

import java.math.BigDecimal;
import java.time.Instant;

/** What a staff member sees when deciding a refund. */
public record PendingRefund(Long refundId, String orderId,
        String customerName, String item, BigDecimal amount, String reason,
        Instant requestedAt) {

    static PendingRefund from(Refund refund) {
        Order order = refund.getOrder();
        return new PendingRefund(refund.getId(), order.getId(),
                order.getCustomer().getName(), order.getItemName(),
                refund.getAmount(), refund.getReason(),
                refund.getRequestedAt());
    }
}
