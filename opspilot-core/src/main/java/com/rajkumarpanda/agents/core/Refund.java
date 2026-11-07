package com.rajkumarpanda.agents.core;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;

@Entity
public class Refund {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Order order;

    private BigDecimal amount;
    private String reason;

    @Enumerated(EnumType.STRING)
    private RefundStatus status;

    private Instant requestedAt;
    private String decidedBy;
    private Instant decidedAt;

    protected Refund() {
        // for JPA
    }

    public Refund(Order order, BigDecimal amount, String reason,
            Instant requestedAt) {
        this.order = order;
        this.amount = amount;
        this.reason = reason;
        this.status = RefundStatus.PENDING;
        this.requestedAt = requestedAt;
    }

    /** A person's decision. Only a pending refund can be decided. */
    void decide(RefundStatus decision, String staff, Instant now) {
        if (status != RefundStatus.PENDING) {
            throw new IllegalStateException(
                    "Refund " + id + " was already decided: " + status);
        }
        this.status = decision;
        this.decidedBy = staff;
        this.decidedAt = now;
    }

    public Long getId() {
        return id;
    }

    public Order getOrder() {
        return order;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getReason() {
        return reason;
    }

    public RefundStatus getStatus() {
        return status;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public String getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
