package com.rajkumarpanda.agents.core;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rajkumarpanda.agents.core.RefundRequest.Outcome;

/**
 * The rules for refunds. Nothing here trusts the caller: an agent, a retry
 * or a double click all get the same checks, and no money moves until a
 * person approves.
 */
@Service
@Transactional
public class RefundService {

    private static final List<RefundStatus> OPEN =
            List.of(RefundStatus.PENDING, RefundStatus.APPROVED);

    private final OrderRepository orders;
    private final RefundRepository refunds;

    public RefundService(OrderRepository orders, RefundRepository refunds) {
        this.orders = orders;
        this.refunds = refunds;
    }

    /** Safe to call twice: a second call changes nothing. */
    public RefundRequest request(String orderId, Long customerId,
            String reason) {
        String id = orderId.trim().toUpperCase(Locale.ROOT);
        Optional<Order> found = orders.findByIdAndCustomerId(id, customerId);
        if (found.isEmpty()) {
            return new RefundRequest(Outcome.NOT_ELIGIBLE, null, null,
                    "No order " + id + " found for this customer.");
        }
        Order order = found.get();
        if (order.getStatus() != OrderStatus.DELIVERED) {
            return new RefundRequest(Outcome.NOT_ELIGIBLE, null, null,
                    "Only delivered orders can be refunded. Order " + id
                            + " is " + order.getStatus() + ".");
        }
        Optional<Refund> open = refunds.findByOrderIdAndStatusIn(id, OPEN);
        if (open.isPresent()) {
            Refund refund = open.get();
            return new RefundRequest(Outcome.ALREADY_OPEN, refund.getId(),
                    refund.getAmount(), "A refund for order " + id
                            + " is already open: " + refund.getStatus());
        }
        // The amount comes from the order, never from the caller.
        Refund refund = refunds.saveAndFlush(new Refund(order,
                order.getTotal(), reason, Instant.now()));
        return new RefundRequest(Outcome.CREATED, refund.getId(),
                refund.getAmount(), "Refund request created. A staff "
                        + "member must approve it before any money moves.");
    }

    @Transactional(readOnly = true)
    public List<PendingRefund> pending() {
        return refunds
                .findByStatusOrderByRequestedAtAsc(RefundStatus.PENDING)
                .stream().map(PendingRefund::from).toList();
    }

    public void approve(Long refundId, String staff) {
        decide(refundId, RefundStatus.APPROVED, staff);
    }

    public void reject(Long refundId, String staff) {
        decide(refundId, RefundStatus.REJECTED, staff);
    }

    private void decide(Long refundId, RefundStatus decision, String staff) {
        refunds.findById(refundId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No refund " + refundId))
                .decide(decision, staff, Instant.now());
    }
}
