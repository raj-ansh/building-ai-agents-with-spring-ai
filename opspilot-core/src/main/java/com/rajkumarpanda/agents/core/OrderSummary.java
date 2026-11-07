package com.rajkumarpanda.agents.core;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * What the rest of OpsPilot (and later the model) may see about an order.
 * A record, not the entity: no lazy loading, no accidental extra fields.
 */
public record OrderSummary(
        String orderId,
        String customerName,
        String item,
        int quantity,
        BigDecimal total,
        OrderStatus status,
        String carrier,
        LocalDate placedOn,
        LocalDate deliveredOn,
        String deliveryNote) {

    static OrderSummary from(Order order) {
        return new OrderSummary(
                order.getId(),
                order.getCustomer().getName(),
                order.getItemName(),
                order.getQuantity(),
                order.getTotal(),
                order.getStatus(),
                order.getCarrier(),
                order.getPlacedOn(),
                order.getDeliveredOn(),
                order.getDeliveryNote());
    }
}
