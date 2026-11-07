package com.rajkumarpanda.agents.tools;

/**
 * Thrown when an order does not exist or belongs to someone else. The
 * message deliberately does not say which: that would leak information.
 */
public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(String orderId) {
        super("No order " + orderId + " found for this customer. Ask the "
                + "customer to check the order ID.");
    }
}
