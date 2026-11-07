package com.rajkumarpanda.agents.tools;

import org.springframework.stereotype.Service;

import com.rajkumarpanda.agents.core.OrderSummary;

/**
 * Stands in for the carriers' tracking APIs. A real version would call
 * SwiftShip and ParcelGo over HTTP; this one derives a status from the
 * order, so the book's examples are repeatable.
 */
@Service
public class ShippingService {

    static final int TRANSIT_DAYS = 5;

    public ShipmentStatus statusOf(OrderSummary order) {
        return switch (order.status()) {
            case PAID -> new ShipmentStatus(order.orderId(), null,
                    "NOT_SHIPPED_YET", order.placedOn().plusDays(
                            TRANSIT_DAYS + 2), null);
            case SHIPPED -> new ShipmentStatus(order.orderId(),
                    order.carrier(), "IN_TRANSIT",
                    order.placedOn().plusDays(TRANSIT_DAYS), null);
            case DELIVERED -> new ShipmentStatus(order.orderId(),
                    order.carrier(), "DELIVERED", null, order.deliveredOn());
            case CANCELLED -> new ShipmentStatus(order.orderId(), null,
                    "CANCELLED", null, null);
        };
    }
}
