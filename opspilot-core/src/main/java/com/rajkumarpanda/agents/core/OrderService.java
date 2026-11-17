package com.rajkumarpanda.agents.core;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read access to Kartly orders. Tools in Chapter 6 call this service. */
@Service
@Transactional(readOnly = true)
public class OrderService {

    private final OrderRepository orders;

    public OrderService(OrderRepository orders) {
        this.orders = orders;
    }

    public Optional<OrderSummary> findOrder(String orderId) {
        if (orderId == null || orderId.isBlank()) {
            return Optional.empty();
        }
        String id = orderId.trim().toUpperCase(Locale.ROOT);
        return orders.findById(id).map(OrderSummary::from);
    }

    /** Up to 10 order IDs that start with the given text. */
    public List<String> orderIdsStartingWith(String prefix) {
        String start = prefix == null ? ""
                : prefix.trim().toUpperCase(Locale.ROOT);
        return orders.findTop10ByIdStartingWithOrderByIdAsc(start).stream()
                .map(Order::getId).toList();
    }

    /** Finds an order only if it belongs to the given customer. */
    public Optional<OrderSummary> findOrderOfCustomer(String orderId,
            Long customerId) {
        if (orderId == null || orderId.isBlank() || customerId == null) {
            return Optional.empty();
        }
        String id = orderId.trim().toUpperCase(Locale.ROOT);
        return orders.findByIdAndCustomerId(id, customerId)
                .map(OrderSummary::from);
    }

    public List<OrderSummary> ordersOfCustomer(Long customerId) {
        return orders.findByCustomerIdOrderByPlacedOnDesc(customerId)
                .stream()
                .map(OrderSummary::from)
                .toList();
    }
}
