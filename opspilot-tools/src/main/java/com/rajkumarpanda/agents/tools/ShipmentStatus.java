package com.rajkumarpanda.agents.tools;

import java.time.LocalDate;

/** What the carrier knows about one order's parcel. */
public record ShipmentStatus(
        String orderId,
        String carrier,
        String state,
        LocalDate estimatedDelivery,
        LocalDate deliveredOn) {
}
