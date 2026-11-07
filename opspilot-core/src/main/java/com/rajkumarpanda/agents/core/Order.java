package com.rajkumarpanda.agents.core;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "orders") // ORDER is a reserved word in SQL
public class Order {

    @Id
    private String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Customer customer;

    private String itemName;
    private int quantity;
    private BigDecimal total;

    @Enumerated(EnumType.STRING)
    private OrderStatus status;

    private String carrier;
    private LocalDate placedOn;
    private LocalDate deliveredOn;

    /** Free text typed by the customer at checkout. Untrusted input. */
    private String deliveryNote;

    protected Order() {
        // for JPA
    }

    public String getId() {
        return id;
    }

    public Customer getCustomer() {
        return customer;
    }

    public String getItemName() {
        return itemName;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public String getCarrier() {
        return carrier;
    }

    public LocalDate getPlacedOn() {
        return placedOn;
    }

    public LocalDate getDeliveredOn() {
        return deliveredOn;
    }

    public String getDeliveryNote() {
        return deliveryNote;
    }
}
